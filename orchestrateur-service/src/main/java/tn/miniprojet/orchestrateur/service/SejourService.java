package tn.miniprojet.orchestrateur.service;

import static tn.miniprojet.orchestrateur.model.Constantes.*;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tn.miniprojet.orchestrateur.model.EtapeSejour;
import tn.miniprojet.orchestrateur.model.Sejour;
import tn.miniprojet.orchestrateur.repository.EtapeSejourRepository;
import tn.miniprojet.orchestrateur.repository.SejourRepository;
import tn.miniprojet.orchestrateur.security.Identite;

@Service
public class SejourService {

    private static final Logger log = LoggerFactory.getLogger(SejourService.class);

    private final SejourRepository sejours;
    private final EtapeSejourRepository etapes;
    private final OrchestrationService orchestration;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public SejourService(SejourRepository sejours, EtapeSejourRepository etapes, OrchestrationService orchestration,
                         Clock clock, PlatformTransactionManager gestionnaire) {
        this.sejours = sejours;
        this.etapes = etapes;
        this.orchestration = orchestration;
        this.clock = clock;
        this.transaction = new TransactionTemplate(gestionnaire);
    }

    public ResultatSejour reserver(String cleBrute, Identite identite, Map<String, Object> corps) {
        if (identite.admin()) {
            log.warn("Création refusée : l'administrateur {} ne peut pas créer de séjour", identite.sujet());
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Un administrateur ne peut pas créer de séjour");
        }
        String client = identite.sujet();
        String cle = Saisie.cleIdempotence(cleBrute);
        long volId = Saisie.entierLong(corps, "volId", 1, Long.MAX_VALUE);
        int nombrePlaces = Saisie.entier(corps, "nombrePlaces", 1, 10);
        long chambreId = Saisie.entierLong(corps, "chambreId", 1, Long.MAX_VALUE);
        int nombreChambres = Saisie.entier(corps, "nombreChambres", 1, 10);
        LocalDate debut = Saisie.date(corps, "dateDebut");
        LocalDate fin = Saisie.date(corps, "dateFin");
        String compte = Saisie.numeroCompte(corps, "compteNumero");
        if (!fin.isAfter(debut)) {
            throw Saisie.erreur("La date 'dateFin' doit être après 'dateDebut'");
        }
        String empreinte = Empreinte.sha256(client + ":" + volId + ":" + nombrePlaces + ":" + chambreId + ":"
                + nombreChambres + ":" + debut + ":" + fin + ":" + compte);

        Optional<Sejour> existant = sejours.findByCleIdempotence(cle);
        if (existant.isPresent()) {
            return rejouer(existant.get(), empreinte);
        }
        LocalDateTime maintenant = maintenant();
        Sejour nouveau = new Sejour();
        nouveau.setId(UUID.randomUUID().toString());
        nouveau.setCleIdempotence(cle);
        nouveau.setEmpreinte(empreinte);
        nouveau.setClientId(client);
        nouveau.setStatut(EN_COURS);
        nouveau.setVolId(volId);
        nouveau.setNombrePlaces(nombrePlaces);
        nouveau.setChambreId(chambreId);
        nouveau.setNombreChambres(nombreChambres);
        nouveau.setDateDebut(debut);
        nouveau.setDateFin(fin);
        nouveau.setCompteNumero(compte);
        nouveau.setCreeA(maintenant);
        nouveau.setMajA(maintenant);
        try {
            transaction.execute(statut -> sejours.saveAndFlush(nouveau));
        } catch (DataIntegrityViolationException e) {
            Sejour gagnant = sejours.findByCleIdempotence(cle).orElseThrow(() -> e);
            return rejouer(gagnant, empreinte);
        }
        log.info("Séjour {} créé pour le client {}", nouveau.getId(), client);
        return new ResultatSejour(orchestration.executer(nouveau.getId()), false);
    }

    public Sejour lire(String id, Identite identite) {
        Sejour sejour = sejours.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Séjour " + id + " introuvable"));
        verifierProprietaire(sejour, identite);
        return sejour;
    }

    public Page<Sejour> lister(Identite identite, String clientFiltre, String statut, String page, String size) {
        String client = identite.admin() ? (clientFiltre == null ? "" : clientFiltre.trim()) : identite.sujet();
        String statutFiltre = statut == null ? "" : statut.trim();
        if (!statutFiltre.isEmpty() && !STATUTS.contains(statutFiltre)) {
            throw Saisie.erreur("Le paramètre 'statut' doit valoir " + String.join(", ", STATUTS));
        }
        int numero = Saisie.parametre(page, "page", 0, 0, 1_000_000);
        int taille = Saisie.parametre(size, "size", 20, 1, 100);
        return sejours.chercher(client, statutFiltre, PageRequest.of(numero, taille, Sort.by("creeA", "id")));
    }

    public List<EtapeSejour> journal(String id, Identite identite) {
        Sejour sejour = lire(id, identite);
        return etapes.findBySejourIdOrderByIdAsc(sejour.getId());
    }

    public String detailDeLEchec(Sejour sejour) {
        List<EtapeSejour> journal = etapes.findBySejourIdOrderByIdAsc(sejour.getId());
        for (int i = journal.size() - 1; i >= 0; i--) {
            EtapeSejour etape = journal.get(i);
            boolean raison = REFUS.equals(etape.getResultat()) || INDISPONIBLE.equals(etape.getResultat());
            if (raison && etape.getDetail() != null && !etape.getEtape().endsWith("_ANNULER")) {
                return etape.getDetail();
            }
        }
        return "Le séjour n'a pas pu être réservé : " + sejour.getCause();
    }

    public ResultatSejour annuler(String id, Identite identite) {
        Sejour sejour = lire(id, identite);
        if (ANNULE.equals(sejour.getStatut())) {
            log.info("Annulation rejouée pour le séjour {}", id);
            return new ResultatSejour(sejour, true);
        }
        if (CONFIRME.equals(sejour.getStatut())) {
            if (sejours.demarrerAnnulation(id, maintenant()) == 1) {
                log.info("Annulation du séjour {} demandée par le client", id);
                return new ResultatSejour(orchestration.executer(id), false);
            }
            return new ResultatSejour(sejours.findById(id).orElseThrow(), true);
        }
        boolean annulationEnCours = ANNULATION_CLIENT.equals(sejour.getCause())
                && (EN_COURS.equals(sejour.getStatut()) || COMPENSATION_INCOMPLETE.equals(sejour.getStatut()));
        if (annulationEnCours) {
            return new ResultatSejour(sejour, true);
        }
        log.warn("Annulation refusée : le séjour {} est {}", id, sejour.getStatut());
        throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Seul un séjour CONFIRME peut être annulé (statut actuel : " + sejour.getStatut() + ")");
    }

    private ResultatSejour rejouer(Sejour existant, String empreinte) {
        if (!existant.getEmpreinte().equals(empreinte)) {
            log.warn("Clé d'idempotence réutilisée avec une autre demande");
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Clé déjà utilisée avec une autre demande");
        }
        log.info("Séjour {} rejoué avec la même clé", existant.getId());
        return new ResultatSejour(existant, true);
    }

    private void verifierProprietaire(Sejour sejour, Identite identite) {
        if (!identite.admin() && !sejour.getClientId().equals(identite.sujet())) {
            log.warn("Accès refusé au séjour {} pour le client {}", sejour.getId(), identite.sujet());
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Ce séjour appartient à un autre client");
        }
    }

    private LocalDateTime maintenant() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MILLIS);
    }
}
