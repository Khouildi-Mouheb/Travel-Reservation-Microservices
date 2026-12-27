package tn.miniprojet.paiement.service;

public final class Masque {

    private Masque() {
    }

    public static String compte(String numero) {
        if (numero == null || numero.length() <= 3) {
            return "***";
        }
        return "***" + numero.substring(numero.length() - 3);
    }
}
