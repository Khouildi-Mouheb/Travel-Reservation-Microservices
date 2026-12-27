package tn.miniprojet.orchestrateur.client;

import java.math.BigDecimal;
import java.util.Map;

/** Résultat d'un appel. Statut 0 : aucune réponse reçue. */
public record Reponse(int statut, Map<String, Object> corps, int tentatives, long dureeMs) {

    public boolean ok() {
        return statut >= 200 && statut < 300;
    }

    /** Refus métier. Un 401 ou 403 est une erreur de configuration (clé d'API), pas un refus. */
    public boolean refus() {
        return statut >= 400 && statut < 500 && statut != 401 && statut != 403 && statut != 429;
    }

    public String texte(String champ) {
        Object valeur = corps.get(champ);
        return valeur == null ? null : valeur.toString();
    }

    public BigDecimal montant() {
        return new BigDecimal(texte("montantTotal"));
    }

    public String detail() {
        String detail = texte("detail");
        return detail != null ? detail : statut == 0 ? "Service injoignable ou trop lent" : "Réponse " + statut;
    }
}
