package tn.miniprojet.orchestrateur.client;

@FunctionalInterface
public interface Pause {

    void attendre(long millisecondes);
}
