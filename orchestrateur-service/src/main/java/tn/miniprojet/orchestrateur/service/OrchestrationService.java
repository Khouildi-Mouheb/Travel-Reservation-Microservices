package tn.miniprojet.orchestrateur.service;

import static tn.miniprojet.orchestrateur.model.Constantes.*;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;
import tn.miniprojet.orchestrateur.client.ClientHttp;
import tn.miniprojet.orchestrateur.client.ReponseService;
import tn.miniprojet.orchestrateur.client.ServiceDistant;
import tn.miniprojet.orchestrateur.model.EtapeSejour;
import tn.miniprojet.orchestrateur.model.Sejour;
import tn.miniprojet.orchestrateur.repository.EtapeSejourRepository;
import tn.miniprojet.orchestrateur.repository.SejourRepository;

@Service
public class OrchestrationService {

    private static final Logger log = LoggerFactory.getLogger(OrchestrationService.class);
    private static final long MARGE_VERROU_SECONDES = 30;

    private final SejourRepository sejours;
    private final EtapeSejourRepository etapes;
    private final ClientHttp client;
    private final Clock clock;
    private final long delaiGlobalSecondes;

    public OrchestrationService(SejourRepository sejours, EtapeSejourRepository etapes, ClientHttp client, Clock clock,
                                @Value("${orchestrateur.deadline-seconds:120}") long delaiGlobalSecondes) {
        this.sejours = sejours;
        this.etapes = etapes;
        this.client = client;
        this.clock = clock;
        this.delaiGlobalSecondes = delaiGlobalSecondes;
    }

    public Sejour executer(String sejourId) {
        LocalDateTime maintenant = maintenant();
        LocalDateTime finDuVerrou = maintenant.plusSeconds(delaiGlobalSecondes + MARGE_VERROU_SECONDES);
        if (sejours.verrouiller(sejourId, finDuVerrou, maintenant) != 1) {
            log.warn("Séjour {} déjà en cours de traitement ailleurs", sejourId);
            return sejours.findById(sejourId).orElseThrow();
        }
        try {
            return avancer(sejours.findById(sejourId).orElseThrow());
        } finally {
            sejours.deverrouiller(sejourId);
        }
    }

    public Sejour avancer(Sejour sejour) {
        Execution execution = new Execution(sejour, clock.instant().plusSeconds(delaiGlobalSecondes));
        if (sejour.getCause() != null) {
            compenser(execution);
            return execution.sejour;
        }
        List<Predicate<Execution>> chaine = List.of(this::verifierVol, this::reserverVol, this::reserverHotel,
                this::payer, this::confirmerVol, this::confirmerHotel);
        for (Predicate<Execution> etape : chaine) {
            if (delaiDepasse(execution) || !etape.test(execution)) {
                return execution.sejour;
            }
        }
        execution.sejour.setStatut(CONFIRME);
        enregistrer(execution);
        log.info("Séjour {} confirmé", sejour.getId());
        return execution.sejour;
    }

    public Sejour reprendreCompensation(Sejour sejour) {
        Execution execution = new Execution(sejour, clock.instant().plusSeconds(delaiGlobalSecondes));
        compenser(execution);
        return execution.sejour;
    }

    public Sejour verifierPaiementInconnu(Sejour sejour) {
        Execution execution = new Execution(sejour, clock.instant().plusSeconds(delaiGlobalSecondes));
        String cle = sejour.getCleIdempotence() + "-paiement";
        ReponseService reponse = client.appeler(ServiceDistant.PAIEMENT, HttpMethod.GET,
                "/transactions?cle=" + encoder(cle), null, null);
        if (!reponse.reussie()) {
            sejours.incrementerTentatives(sejour.getId());
            log.warn("Séjour {} : le service Paiement ne répond toujours pas, séjour laissé A_VERIFIER", sejour.getId());
            return sejour;
        }
        Map<?, ?> transaction = reponse.premierElement();
        if (transaction == null) {
            journal(execution, PAIEMENT_DEBITER, REFUS, 404, "Aucune transaction trouvée avec la clé du paiement", 1);
            echec(execution, SERVICE_INDISPONIBLE);
            return execution.sejour;
        }
        if (!"REUSSIE".equals(String.valueOf(transaction.get("statut")))) {
            journal(execution, PAIEMENT_DEBITER, REFUS, 409, "Transaction " + transaction.get("statut"), 1);
            echec(execution, SOLDE_INSUFFISANT);
            return execution.sejour;
        }
        sejour.setTransactionId(String.valueOf(transaction.get("id")));
        sejour.setStatut(EN_COURS);
        journal(execution, PAIEMENT_DEBITER, OK, 200, "Transaction retrouvée à la reprise", 1);
        enregistrer(execution);
        return avancer(execution.sejour);
    }

    private boolean verifierVol(Execution e) {
        if (fait(e, VOL_VERIFIER)) {
            return true;
        }
        Sejour s = e.sejour;
        ReponseService reponse = client.appeler(ServiceDistant.VOL, HttpMethod.GET, "/vols/" + s.getVolId(), null, null);
        if (!reponse.reussie()) {
            return echouerEtape(e, VOL_VERIFIER, reponse);
        }
        LocalDate jour = jourDeDepart(reponse);
        if (!s.getDateDebut().equals(jour)) {
            journal(e, VOL_VERIFIER, REFUS, 409,
                    "Le vol part le " + jour + " mais le séjour commence le " + s.getDateDebut(), reponse.tentatives());
            return echec(e, DATES_INCOHERENTES);
        }
        journal(e, VOL_VERIFIER, OK, reponse.statut(), "Vol " + s.getVolId() + " vérifié", reponse.tentatives());
        return true;
    }

    private boolean reserverVol(Execution e) {
        Sejour s = e.sejour;
        if (s.getResaVolId() != null) {
            return true;
        }
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("volId", s.getVolId());
        corps.put("nombre", s.getNombrePlaces());
        ReponseService reponse = reserverChez(e, VOL_RESERVER, ServiceDistant.VOL, corps, "-vol");
        if (reponse == null) {
            return false;
        }
        s.setResaVolId(String.valueOf(reponse.champ("id")));
        e.montantVol = montant(reponse.champ("montantTotal"));
        enregistrer(e);
        return true;
    }

    private boolean reserverHotel(Execution e) {
        Sejour s = e.sejour;
        if (s.getResaHotelId() != null) {
            return true;
        }
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("chambreId", s.getChambreId());
        corps.put("nombre", s.getNombreChambres());
        corps.put("dateDebut", s.getDateDebut().toString());
        corps.put("dateFin", s.getDateFin().toString());
        ReponseService reponse = reserverChez(e, HOTEL_RESERVER, ServiceDistant.HOTEL, corps, "-hotel");
        if (reponse == null) {
            return false;
        }
        s.setResaHotelId(String.valueOf(reponse.champ("id")));
        e.montantHotel = montant(reponse.champ("montantTotal"));
        enregistrer(e);
        return true;
    }

    private ReponseService reserverChez(Execution e, String etape, ServiceDistant service, Map<String, Object> corps,
                                        String suffixe) {
        String cle = e.sejour.getCleIdempotence() + suffixe;
        ReponseService reponse = client.appeler(service, HttpMethod.POST, "/reservations", corps, cle);
        if (reponse.reussie()) {
            journal(e, etape, OK, reponse.statut(), "Réservation " + reponse.champ("id"), reponse.tentatives());
            return reponse;
        }
        if (reponse.refusMetier()) {
            journal(e, etape, REFUS, reponse.statut(), reponse.detail(), reponse.tentatives());
            echec(e, causeDuRefus(etape, reponse.statut()));
            return null;
        }
        ReponseService recherche = client.appeler(service, HttpMethod.GET, "/reservations?cle=" + encoder(cle), null, null);
        Map<?, ?> trouvee = recherche.reussie() ? recherche.premierElement() : null;
        if (trouvee != null) {
            journal(e, etape, OK, 200, "Réservation " + trouvee.get("id") + " retrouvée par sa clé", reponse.tentatives());
            return new ReponseService(200, trouvee, null, reponse.tentatives());
        }
        journal(e, etape, INDISPONIBLE, reponse.statut(), reponse.detail(), reponse.tentatives());
        echec(e, SERVICE_INDISPONIBLE);
        return null;
    }

    private boolean payer(Execution e) {
        Sejour s = e.sejour;
        if (s.getTransactionId() != null) {
            return true;
        }
        BigDecimal montant = montantAPayer(e);
        if (montant == null) {
            log.warn("Séjour {} : montant des réservations illisible, reprise plus tard", s.getId());
            return attendre(e);
        }
        s.setMontantTotal(montant);
        enregistrer(e);
        String cle = s.getCleIdempotence() + "-paiement";
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("montant", montant);
        ReponseService reponse = client.appeler(ServiceDistant.PAIEMENT, HttpMethod.POST,
                "/comptes/" + encoder(s.getCompteNumero()) + "/debits", corps, cle);
        if (reponse.reussie()) {
            s.setTransactionId(String.valueOf(reponse.champ("id")));
            journal(e, PAIEMENT_DEBITER, OK, reponse.statut(), "Transaction " + s.getTransactionId(), reponse.tentatives());
            enregistrer(e);
            return true;
        }
        if (reponse.refusMetier()) {
            journal(e, PAIEMENT_DEBITER, REFUS, reponse.statut(), reponse.detail(), reponse.tentatives());
            return echec(e, causeDuRefus(PAIEMENT_DEBITER, reponse.statut()));
        }
        return retrouverPaiement(e, cle, reponse);
    }

    private boolean retrouverPaiement(Execution e, String cle, ReponseService reponse) {
        Sejour s = e.sejour;
        ReponseService recherche = client.appeler(ServiceDistant.PAIEMENT, HttpMethod.GET,
                "/transactions?cle=" + encoder(cle), null, null);
        Map<?, ?> transaction = recherche.reussie() ? recherche.premierElement() : null;
        if (transaction != null && "REUSSIE".equals(String.valueOf(transaction.get("statut")))) {
            s.setTransactionId(String.valueOf(transaction.get("id")));
            journal(e, PAIEMENT_DEBITER, OK, 200, "Transaction " + s.getTransactionId() + " retrouvée par sa clé",
                    reponse.tentatives());
            enregistrer(e);
            return true;
        }
        if (transaction != null) {
            journal(e, PAIEMENT_DEBITER, REFUS, 409, "Transaction " + transaction.get("statut"), reponse.tentatives());
            return echec(e, SOLDE_INSUFFISANT);
        }
        journal(e, PAIEMENT_DEBITER, INDISPONIBLE, reponse.statut(), "Résultat du paiement inconnu : " + reponse.detail(),
                reponse.tentatives());
        s.setStatut(A_VERIFIER);
        enregistrer(e);
        log.warn("Séjour {} : résultat du paiement inconnu, statut A_VERIFIER", s.getId());
        return false;
    }

    private boolean confirmerVol(Execution e) {
        return confirmer(e, VOL_CONFIRMER, ServiceDistant.VOL, e.sejour.getResaVolId());
    }

    private boolean confirmerHotel(Execution e) {
        return confirmer(e, HOTEL_CONFIRMER, ServiceDistant.HOTEL, e.sejour.getResaHotelId());
    }

    private boolean confirmer(Execution e, String etape, ServiceDistant service, String reservationId) {
        if (fait(e, etape)) {
            return true;
        }
        ReponseService reponse = client.appeler(service, HttpMethod.POST,
                "/reservations/" + reservationId + "/confirmations", null, null);
        if (reponse.reussie()) {
            journal(e, etape, OK, reponse.statut(), "Réservation " + reservationId + " confirmée", reponse.tentatives());
            return true;
        }
        if (reponse.refusMetier()) {
            journal(e, etape, REFUS, reponse.statut(), reponse.detail(), reponse.tentatives());
            return echec(e, RESERVATION_EXPIREE);
        }
        journal(e, etape, INDISPONIBLE, reponse.statut(), reponse.detail(), reponse.tentatives());
        return attendre(e);
    }

    private void compenser(Execution e) {
        Sejour s = e.sejour;
        boolean terminee = annulerPaiement(e) && annulerHotel(e) && annulerVol(e);
        if (terminee) {
            s.setStatut(ANNULATION_CLIENT.equals(s.getCause()) ? ANNULE : ECHEC);
            log.info("Séjour {} : compensation terminée, statut {} ({})", s.getId(), s.getStatut(), s.getCause());
        } else {
            s.setStatut(COMPENSATION_INCOMPLETE);
            log.warn("Séjour {} : compensation incomplète, la tâche de reprise la terminera", s.getId());
        }
        enregistrer(e);
    }

    private boolean annulerPaiement(Execution e) {
        Sejour s = e.sejour;
        if (s.getTransactionId() == null || terminee(e, PAIEMENT_ANNULER)) {
            return true;
        }
        ReponseService reponse = client.appeler(ServiceDistant.PAIEMENT, HttpMethod.POST,
                "/transactions/" + s.getTransactionId() + "/annulations", null, null);
        if (reponse.reussie()) {
            journal(e, PAIEMENT_ANNULER, OK, reponse.statut(), "Transaction " + s.getTransactionId() + " annulée",
                    reponse.tentatives());
            return true;
        }
        journal(e, PAIEMENT_ANNULER, reponse.refusMetier() ? ERREUR : INDISPONIBLE, reponse.statut(), reponse.detail(),
                reponse.tentatives());
        return false;
    }

    private boolean annulerHotel(Execution e) {
        return annulerReservation(e, HOTEL_ANNULER, ServiceDistant.HOTEL, e.sejour.getResaHotelId());
    }

    private boolean annulerVol(Execution e) {
        return annulerReservation(e, VOL_ANNULER, ServiceDistant.VOL, e.sejour.getResaVolId());
    }

    private boolean annulerReservation(Execution e, String etape, ServiceDistant service, String reservationId) {
        if (reservationId == null || terminee(e, etape)) {
            return true;
        }
        ReponseService reponse = client.appeler(service, HttpMethod.POST,
                "/reservations/" + reservationId + "/annulations", null, null);
        if (reponse.reussie()) {
            journal(e, etape, OK, reponse.statut(), "Réservation " + reservationId + " annulée", reponse.tentatives());
            return true;
        }
        if (reponse.refusMetier()) {
            journal(e, etape, REFUS, reponse.statut(), reponse.detail(), reponse.tentatives());
            return true;
        }
        journal(e, etape, INDISPONIBLE, reponse.statut(), reponse.detail(), reponse.tentatives());
        return false;
    }

    private boolean echouerEtape(Execution e, String etape, ReponseService reponse) {
        if (reponse.refusMetier()) {
            journal(e, etape, REFUS, reponse.statut(), reponse.detail(), reponse.tentatives());
            return echec(e, causeDuRefus(etape, reponse.statut()));
        }
        journal(e, etape, INDISPONIBLE, reponse.statut(), reponse.detail(), reponse.tentatives());
        return echec(e, SERVICE_INDISPONIBLE);
    }

    private boolean echec(Execution e, String cause) {
        e.sejour.setCause(cause);
        enregistrer(e);
        compenser(e);
        return false;
    }

    private boolean attendre(Execution e) {
        e.sejour.setStatut(EN_COURS);
        enregistrer(e);
        return false;
    }

    private boolean delaiDepasse(Execution e) {
        if (clock.instant().isBefore(e.limite)) {
            return false;
        }
        log.warn("Séjour {} : délai global de {} s dépassé", e.sejour.getId(), delaiGlobalSecondes);
        if (e.sejour.getTransactionId() == null && !A_VERIFIER.equals(e.sejour.getStatut())) {
            echec(e, SERVICE_INDISPONIBLE);
        } else {
            attendre(e);
        }
        return true;
    }

    private String causeDuRefus(String etape, int statutHttp) {
        if (statutHttp == 404) {
            return RESSOURCE_INTROUVABLE;
        }
        if (statutHttp == 409) {
            return switch (etape) {
                case VOL_RESERVER -> VOL_COMPLET;
                case HOTEL_RESERVER -> CHAMBRE_COMPLETE;
                case PAIEMENT_DEBITER -> SOLDE_INSUFFISANT;
                case VOL_VERIFIER -> DATES_INCOHERENTES;
                default -> RESERVATION_EXPIREE;
            };
        }
        if (statutHttp == 400) {
            return HOTEL_RESERVER.equals(etape) ? DATES_INCOHERENTES : RESSOURCE_INTROUVABLE;
        }
        return SERVICE_INDISPONIBLE;
    }

    private BigDecimal montantAPayer(Execution e) {
        Sejour s = e.sejour;
        if (s.getMontantTotal() != null) {
            return s.getMontantTotal();
        }
        if (e.montantVol == null) {
            e.montantVol = lireMontant(ServiceDistant.VOL, s.getResaVolId());
        }
        if (e.montantHotel == null) {
            e.montantHotel = lireMontant(ServiceDistant.HOTEL, s.getResaHotelId());
        }
        if (e.montantVol == null || e.montantHotel == null) {
            return null;
        }
        return e.montantVol.add(e.montantHotel).setScale(3);
    }

    private BigDecimal lireMontant(ServiceDistant service, String reservationId) {
        ReponseService reponse = client.appeler(service, HttpMethod.GET, "/reservations/" + reservationId, null, null);
        return reponse.reussie() ? montant(reponse.champ("montantTotal")) : null;
    }

    private BigDecimal montant(Object valeur) {
        return valeur == null ? null : new BigDecimal(valeur.toString());
    }

    private LocalDate jourDeDepart(ReponseService reponse) {
        Object valeur = reponse.champ("dateDepart");
        if (valeur == null) {
            return null;
        }
        return OffsetDateTime.parse(valeur.toString()).withOffsetSameInstant(ZoneOffset.UTC).toLocalDate();
    }

    private boolean fait(Execution e, String etape) {
        return etapes.existsBySejourIdAndEtapeAndResultatIn(e.sejour.getId(), etape, List.of(OK));
    }

    private boolean terminee(Execution e, String etape) {
        return etapes.existsBySejourIdAndEtapeAndResultatIn(e.sejour.getId(), etape, List.of(OK, REFUS));
    }

    private void journal(Execution e, String etape, String resultat, int statutHttp, String detail, int tentatives) {
        EtapeSejour ligne = new EtapeSejour();
        ligne.setSejourId(e.sejour.getId());
        ligne.setEtape(etape);
        ligne.setResultat(resultat);
        ligne.setHttpStatus(statutHttp == 0 ? null : statutHttp);
        ligne.setDetail(detail == null ? null : detail.substring(0, Math.min(detail.length(), 255)));
        ligne.setTentatives(tentatives);
        ligne.setCreeA(maintenant());
        etapes.save(ligne);
        if (OK.equals(resultat)) {
            log.info("Séjour {} étape {} : {} ({} tentative(s))", e.sejour.getId(), etape, resultat, tentatives);
        } else {
            log.warn("Séjour {} étape {} : {} - {} ({} tentative(s))", e.sejour.getId(), etape, resultat, detail, tentatives);
        }
    }

    private void enregistrer(Execution e) {
        e.sejour.setMajA(maintenant());
        sejours.save(e.sejour);
    }

    private LocalDateTime maintenant() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MILLIS);
    }

    private String encoder(String texte) {
        return URLEncoder.encode(texte, StandardCharsets.UTF_8);
    }

    private static final class Execution {

        private final Sejour sejour;
        private final Instant limite;
        private BigDecimal montantVol;
        private BigDecimal montantHotel;

        private Execution(Sejour sejour, Instant limite) {
            this.sejour = sejour;
            this.limite = limite;
        }
    }
}
