package tn.miniprojet.orchestrateur.security;

public class TropDeTentativesException extends RuntimeException {

    private final long attenteSecondes;

    public TropDeTentativesException(long attenteSecondes) {
        super("Trop de tentatives de connexion");
        this.attenteSecondes = attenteSecondes;
    }

    public long attenteSecondes() {
        return attenteSecondes;
    }
}
