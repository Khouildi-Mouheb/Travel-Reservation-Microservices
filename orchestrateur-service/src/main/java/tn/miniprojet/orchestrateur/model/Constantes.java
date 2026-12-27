package tn.miniprojet.orchestrateur.model;

import java.util.List;

public final class Constantes {

    public static final String EN_COURS = "EN_COURS";
    public static final String CONFIRME = "CONFIRME";
    public static final String ECHEC = "ECHEC";
    public static final String A_VERIFIER = "A_VERIFIER";
    public static final String COMPENSATION_INCOMPLETE = "COMPENSATION_INCOMPLETE";
    public static final String ANNULE = "ANNULE";
    public static final List<String> STATUTS = List.of(EN_COURS, CONFIRME, ECHEC, A_VERIFIER, COMPENSATION_INCOMPLETE, ANNULE);

    public static final String VOL_COMPLET = "VOL_COMPLET";
    public static final String CHAMBRE_COMPLETE = "CHAMBRE_COMPLETE";
    public static final String DATES_INCOHERENTES = "DATES_INCOHERENTES";
    public static final String RESSOURCE_INTROUVABLE = "RESSOURCE_INTROUVABLE";
    public static final String SOLDE_INSUFFISANT = "SOLDE_INSUFFISANT";
    public static final String RESERVATION_EXPIREE = "RESERVATION_EXPIREE";
    public static final String SERVICE_INDISPONIBLE = "SERVICE_INDISPONIBLE";
    public static final String ANNULATION_CLIENT = "ANNULATION_CLIENT";

    public static final String VOL_VERIFIER = "VOL_VERIFIER";
    public static final String VOL_RESERVER = "VOL_RESERVER";
    public static final String HOTEL_RESERVER = "HOTEL_RESERVER";
    public static final String PAIEMENT_DEBITER = "PAIEMENT_DEBITER";
    public static final String VOL_CONFIRMER = "VOL_CONFIRMER";
    public static final String HOTEL_CONFIRMER = "HOTEL_CONFIRMER";
    public static final String PAIEMENT_ANNULER = "PAIEMENT_ANNULER";
    public static final String HOTEL_ANNULER = "HOTEL_ANNULER";
    public static final String VOL_ANNULER = "VOL_ANNULER";

    public static final String OK = "OK";
    public static final String REFUS = "REFUS";
    public static final String INDISPONIBLE = "INDISPONIBLE";
    public static final String ERREUR = "ERREUR";

    private Constantes() {
    }
}
