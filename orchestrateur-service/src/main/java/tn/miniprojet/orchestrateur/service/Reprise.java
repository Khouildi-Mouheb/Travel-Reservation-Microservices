package tn.miniprojet.orchestrateur.service;

import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tn.miniprojet.orchestrateur.model.Sejour;
import tn.miniprojet.orchestrateur.model.Statut;
import tn.miniprojet.orchestrateur.repository.SejourRepository;

/** Termine les séjours restés inachevés (panne d'un service ou arrêt de l'orchestrateur). */
@Component
public class Reprise {

    private static final Logger log = LoggerFactory.getLogger(Reprise.class);
    private static final List<Statut> INACHEVES =
            List.of(Statut.EN_COURS, Statut.A_VERIFIER, Statut.COMPENSATION_INCOMPLETE);

    private final SejourRepository sejours;
    private final Saga saga;
    private final long ageSecondes;

    public Reprise(SejourRepository sejours, Saga saga, @Value("${reprise.age-secondes}") long ageSecondes) {
        this.sejours = sejours;
        this.saga = saga;
        this.ageSecondes = ageSecondes;
    }

    @Scheduled(fixedDelayString = "${reprise.intervalle-ms}", initialDelayString = "${reprise.intervalle-ms}")
    public void reprendre() {
        for (Sejour s : sejours.findByStatutInAndMajABefore(INACHEVES, Instant.now().minusSeconds(ageSecondes))) {
            try {
                if (s.statut == Statut.COMPENSATION_INCOMPLETE) {
                    saga.annuler(s);
                } else {
                    saga.reserver(s);
                }
            } catch (RuntimeException e) {
                log.warn("Reprise du séjour {} impossible : {}", s.id, e.getMessage());
            }
        }
    }
}
