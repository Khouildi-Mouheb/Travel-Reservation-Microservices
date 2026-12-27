package tn.miniprojet.orchestrateur.service;

import static tn.miniprojet.orchestrateur.client.ServiceDistant.HOTEL;
import static tn.miniprojet.orchestrateur.client.ServiceDistant.PAIEMENT;
import static tn.miniprojet.orchestrateur.client.ServiceDistant.VOL;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tn.miniprojet.orchestrateur.client.Reponse;
import tn.miniprojet.orchestrateur.client.ServiceClient;
import tn.miniprojet.orchestrateur.client.ServiceDistant;
import tn.miniprojet.orchestrateur.model.EtapeSejour;
import tn.miniprojet.orchestrateur.model.Sejour;
import tn.miniprojet.orchestrateur.model.Statut;
import tn.miniprojet.orchestrateur.repository.EtapeSejourRepository;
import tn.miniprojet.orchestrateur.repository.SejourRepository;

/**
 * Déroulé d'un séjour : 6 étapes dans l'ordre, annulation si l'une échoue.
 * Les deux méthodes publiques peuvent être relancées sans danger : les appels sont idempotents.
 */
@Service
public class Saga {

    public static final String ANNULATION_CLIENT = "ANNULATION_CLIENT";
    public static final String SERVICE_INDISPONIBLE = "SERVICE_INDISPONIBLE";
    private static final Logger log = LoggerFactory.getLogger(Saga.class);

    private final ServiceClient client;
    private final SejourRepository sejours;
    private final EtapeSejourRepository etapes;

    public Saga(ServiceClient client, SejourRepository sejours, EtapeSejourRepository etapes) {
        this.client = client;
        this.sejours = sejours;
        this.etapes = etapes;
    }

    public void reserver(Sejour s) {
        changerStatut(s, Statut.EN_COURS);
        boolean reussi = verifierVol(s) && reserverVol(s) && reserverHotel(s) && payer(s)
                && confirmer(s, "VOL_CONFIRMER", VOL, s.resaVolId)
                && confirmer(s, "HOTEL_CONFIRMER", HOTEL, s.resaHotelId);
        if (reussi) {
            terminer(s, Statut.CONFIRME);
        }
    }

    /** Compensation : rembourse et libère tout ce qui a été fait. */
    public void annuler(Sejour s) {
        changerStatut(s, Statut.COMPENSATION_INCOMPLETE);
        // "&" et non "&&" : on tente les trois annulations même si l'une échoue
        boolean complet = defaire(s, "PAIEMENT_ANNULER", PAIEMENT, "/transactions/", s.transactionId)
                & defaire(s, "HOTEL_ANNULER", HOTEL, "/reservations/", s.resaHotelId)
                & defaire(s, "VOL_ANNULER", VOL, "/reservations/", s.resaVolId);
        if (complet) {
            terminer(s, ANNULATION_CLIENT.equals(s.cause) ? Statut.ANNULE : Statut.ECHEC);
        }
    }

    private boolean verifierVol(Sejour s) {
        if (s.resaVolId != null) {
            return true;
        }
        Reponse r = noter(s, "VOL_VERIFIER", client.get(VOL, "/vols/" + s.volId));
        if (!r.ok()) {
            return echouer(s, r, "RESSOURCE_INTROUVABLE");
        }
        var depart = OffsetDateTime.parse(r.texte("dateDepart")).toLocalDate();
        if (!depart.equals(s.dateDebut)) {
            return echouer(s, "DATES_INCOHERENTES", "Le vol part le " + depart + ", pas le " + s.dateDebut);
        }
        return true;
    }

    private boolean reserverVol(Sejour s) {
        if (s.resaVolId != null) {
            return true;
        }
        Reponse r = noter(s, "VOL_RESERVER", client.post(VOL, "/reservations",
                Map.of("volId", s.volId, "nombre", s.nombrePlaces), s.id + "-vol"));
        if (!r.ok()) {
            return echouer(s, r, "VOL_COMPLET");
        }
        s.resaVolId = r.texte("id");
        s.montantVol = r.montant();
        enregistrer(s);
        return true;
    }

    private boolean reserverHotel(Sejour s) {
        if (s.resaHotelId != null) {
            return true;
        }
        Reponse r = noter(s, "HOTEL_RESERVER", client.post(HOTEL, "/reservations",
                Map.of("chambreId", s.chambreId, "nombre", s.nombreChambres,
                        "dateDebut", s.dateDebut.toString(), "dateFin", s.dateFin.toString()), s.id + "-hotel"));
        if (!r.ok()) {
            return echouer(s, r, r.statut() == 400 ? "DATES_INCOHERENTES" : "CHAMBRE_COMPLETE");
        }
        s.resaHotelId = r.texte("id");
        s.montantHotel = r.montant();
        enregistrer(s);
        return true;
    }

    private boolean payer(Sejour s) {
        if (s.transactionId != null) {
            return true;
        }
        Reponse r = noter(s, "PAIEMENT_DEBITER", client.post(PAIEMENT, "/comptes/" + s.compteNumero + "/debits",
                Map.of("montant", s.montantTotal()), s.id + "-paiement"));
        if (r.refus()) {
            return echouer(s, r, "SOLDE_INSUFFISANT");
        }
        if (!r.ok()) {
            // Débité ou non ? On ne sait pas : la reprise renverra le même débit avec la même clé.
            changerStatut(s, Statut.A_VERIFIER);
            return false;
        }
        s.transactionId = r.texte("id");
        enregistrer(s);
        return true;
    }

    private boolean confirmer(Sejour s, String etape, ServiceDistant service, String reservationId) {
        Reponse r = noter(s, etape, client.post(service, "/reservations/" + reservationId + "/confirmations", null, null));
        // Sans réponse, le séjour reste EN_COURS et la reprise recommencera.
        return r.ok() || (r.refus() && echouer(s, r, "RESERVATION_EXPIREE"));
    }

    private boolean defaire(Sejour s, String etape, ServiceDistant service, String chemin, String id) {
        if (id == null) {
            return true;
        }
        Reponse r = noter(s, etape, client.post(service, chemin + id + "/annulations", null, null));
        // 409 sur une réservation : elle a déjà expiré, donc le stock est déjà libéré.
        return r.ok() || (r.statut() == 409 && service != PAIEMENT);
    }

    private boolean echouer(Sejour s, Reponse r, String causeDuRefus) {
        String cause = !r.refus() ? SERVICE_INDISPONIBLE : r.statut() == 404 ? "RESSOURCE_INTROUVABLE" : causeDuRefus;
        return echouer(s, cause, r.detail());
    }

    private boolean echouer(Sejour s, String cause, String detail) {
        s.cause = cause;
        s.detail = couper(detail);
        annuler(s);
        return false;
    }

    private void terminer(Sejour s, Statut statut) {
        if (s.dureeMs == null) {
            s.dureeMs = Duration.between(s.creeA, Instant.now()).toMillis();
        }
        changerStatut(s, statut);
    }

    private void changerStatut(Sejour s, Statut statut) {
        s.statut = statut;
        enregistrer(s);
        log.info("Séjour {} : {} {}", s.id, statut, s.cause == null ? "" : s.cause);
    }

    private void enregistrer(Sejour s) {
        s.majA = Instant.now();
        s.version = sejours.saveAndFlush(s).version;
    }

    private Reponse noter(Sejour s, String etape, Reponse r) {
        EtapeSejour ligne = new EtapeSejour();
        ligne.sejourId = s.id;
        ligne.etape = etape;
        ligne.resultat = r.ok() ? "OK" : r.refus() ? "REFUS" : "INDISPONIBLE";
        ligne.httpStatus = r.statut() == 0 ? null : r.statut();
        ligne.detail = r.ok() ? null : couper(r.detail());
        ligne.tentatives = r.tentatives();
        ligne.dureeMs = r.dureeMs();
        etapes.save(ligne);
        return r;
    }

    private String couper(String texte) {
        return texte.substring(0, Math.min(texte.length(), 255));
    }
}
