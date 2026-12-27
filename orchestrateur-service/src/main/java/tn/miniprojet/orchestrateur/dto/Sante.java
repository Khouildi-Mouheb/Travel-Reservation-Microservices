package tn.miniprojet.orchestrateur.dto;

/** État de chaque service vu par l'orchestrateur. */
public record Sante(Etat vol, Etat hotel, Etat paiement) {

    public record Etat(boolean joignable, String disjoncteur) {
    }
}
