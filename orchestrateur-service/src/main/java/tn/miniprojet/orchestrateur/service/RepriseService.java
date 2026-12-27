package tn.miniprojet.orchestrateur.service;

import static tn.miniprojet.orchestrateur.model.Constantes.*;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tn.miniprojet.orchestrateur.model.Sejour;
import tn.miniprojet.orchestrateur.repository.SejourRepository;

@Service
public class RepriseService {

    private static final Logger log = LoggerFactory.getLogger(RepriseService.class);
    private static final long DUREE_VERROU_SECONDES = 120;

    private final SejourRepository sejours;
    private final OrchestrationService orchestration;
    private final Clock clock;
    private final long perimeSecondes;

    public RepriseService(SejourRepository sejours, OrchestrationService orchestration, Clock clock,
                          @Value("${orchestrateur.reconciliation.stale-seconds:150}") long perimeSecondes) {
        this.sejours = sejours;
        this.orchestration = orchestration;
        this.clock = clock;
        this.perimeSecondes = perimeSecondes;
    }

    public int reprendre() {
        LocalDateTime limite = maintenant().minusSeconds(perimeSecondes);
        List<String> identifiants = sejours.aReprendre(limite);
        int traites = 0;
        for (String id : identifiants) {
            if (traiter(id)) {
                traites++;
            }
        }
        return traites;
    }

    private boolean traiter(String id) {
        LocalDateTime maintenant = maintenant();
        if (sejours.verrouiller(id, maintenant.plusSeconds(DUREE_VERROU_SECONDES), maintenant) != 1) {
            return false;
        }
        MDC.put("correlationId", "reprise-" + id.substring(0, 8));
        try {
            Sejour sejour = sejours.findById(id).orElseThrow();
            log.info("Reprise du séjour {} (statut {})", id, sejour.getStatut());
            Sejour resultat = reprendreSelonLeStatut(sejour);
            if (COMPENSATION_INCOMPLETE.equals(resultat.getStatut())) {
                sejours.incrementerTentatives(id);
            }
            log.info("Séjour {} après reprise : {}", id, resultat.getStatut());
            return true;
        } catch (RuntimeException e) {
            log.error("Échec de la reprise du séjour {}", id, e);
            return false;
        } finally {
            sejours.deverrouiller(id);
            MDC.remove("correlationId");
        }
    }

    private Sejour reprendreSelonLeStatut(Sejour sejour) {
        if (COMPENSATION_INCOMPLETE.equals(sejour.getStatut())) {
            return orchestration.reprendreCompensation(sejour);
        }
        if (A_VERIFIER.equals(sejour.getStatut())) {
            return orchestration.verifierPaiementInconnu(sejour);
        }
        return orchestration.avancer(sejour);
    }

    private LocalDateTime maintenant() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MILLIS);
    }
}
