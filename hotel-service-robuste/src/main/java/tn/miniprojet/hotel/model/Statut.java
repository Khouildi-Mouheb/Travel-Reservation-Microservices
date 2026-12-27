package tn.miniprojet.hotel.model;

import java.util.List;

public final class Statut {

    public static final String EN_ATTENTE = "EN_ATTENTE";
    public static final String CONFIRMEE = "CONFIRMEE";
    public static final String ANNULEE = "ANNULEE";
    public static final String EXPIREE = "EXPIREE";
    public static final List<String> TOUS = List.of(EN_ATTENTE, CONFIRMEE, ANNULEE, EXPIREE);

    private Statut() {
    }
}
