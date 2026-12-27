package tn.miniprojet.orchestrateur.client;

import java.util.List;
import java.util.Map;

public record ReponseService(int statut, Object corps, String erreur, int tentatives, long retryAfterMs) {

    public ReponseService(int statut, Object corps, String erreur, int tentatives) {
        this(statut, corps, erreur, tentatives, 0);
    }

    public boolean reussie() {
        return statut >= 200 && statut < 300;
    }

    public boolean refusMetier() {
        return statut >= 400 && statut < 500;
    }

    public boolean inconnue() {
        return !reussie() && !refusMetier();
    }

    public String detail() {
        if (corps instanceof Map<?, ?> map && map.get("detail") != null) {
            return String.valueOf(map.get("detail"));
        }
        if (erreur != null) {
            return erreur;
        }
        return "Réponse " + statut;
    }

    public Object champ(String nom) {
        if (corps instanceof Map<?, ?> map) {
            return map.get(nom);
        }
        return null;
    }

    public Map<?, ?> premierElement() {
        if (corps instanceof List<?> liste && !liste.isEmpty() && liste.get(0) instanceof Map<?, ?> map) {
            return map;
        }
        return null;
    }
}
