package tn.miniprojet.orchestrateur.client;

public enum ServiceDistant {
    VOL("vol"),
    HOTEL("hotel"),
    PAIEMENT("paiement");

    private final String nom;

    ServiceDistant(String nom) {
        this.nom = nom;
    }

    public String nom() {
        return nom;
    }
}
