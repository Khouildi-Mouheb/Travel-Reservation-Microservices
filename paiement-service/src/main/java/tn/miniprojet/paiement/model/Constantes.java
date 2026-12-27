package tn.miniprojet.paiement.model;

import java.util.List;

public final class Constantes {

    public static final String DEBIT = "DEBIT";
    public static final String CREDIT = "CREDIT";
    public static final String AJUSTEMENT = "AJUSTEMENT";
    public static final String REUSSIE = "REUSSIE";
    public static final String REFUSEE = "REFUSEE";
    public static final String ANNULEE = "ANNULEE";
    public static final List<String> TYPES = List.of(DEBIT, CREDIT, AJUSTEMENT);
    public static final List<String> STATUTS = List.of(REUSSIE, REFUSEE, ANNULEE);

    private Constantes() {
    }
}
