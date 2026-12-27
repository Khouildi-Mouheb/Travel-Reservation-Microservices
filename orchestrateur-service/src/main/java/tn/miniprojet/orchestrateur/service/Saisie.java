package tn.miniprojet.orchestrateur.service;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class Saisie {

    private static final Pattern COMPTE_VALIDE = Pattern.compile("[A-Za-z0-9-]{1,20}");

    private Saisie() {
    }

    public static String cleIdempotence(String valeur) {
        if (valeur == null || valeur.isBlank()) {
            throw erreur("L'en-tête Idempotency-Key est obligatoire");
        }
        if (valeur.length() > 90) {
            throw erreur("L'en-tête Idempotency-Key ne doit pas dépasser 90 caractères");
        }
        return valeur;
    }

    public static String numeroCompte(Map<String, Object> corps, String champ) {
        Object valeur = corps.get(champ);
        if (!(valeur instanceof String texte) || !COMPTE_VALIDE.matcher(texte.trim()).matches()) {
            throw erreur("Le champ '" + champ + "' est obligatoire (1 à 20 caractères parmi A-Z a-z 0-9 -)");
        }
        return texte.trim();
    }

    public static long entierLong(Map<String, Object> corps, String champ, long min, long max) {
        Object valeur = corps.get(champ);
        if (!(valeur instanceof Integer) && !(valeur instanceof Long) && !(valeur instanceof Short)) {
            throw erreur("Le champ '" + champ + "' est obligatoire et doit être un nombre entier");
        }
        long nombre = ((Number) valeur).longValue();
        if (nombre < min || nombre > max) {
            throw erreur("Le champ '" + champ + "' doit être compris entre " + min + " et " + max);
        }
        return nombre;
    }

    public static int entier(Map<String, Object> corps, String champ, int min, int max) {
        return (int) entierLong(corps, champ, min, max);
    }

    public static LocalDate date(Map<String, Object> corps, String champ) {
        Object valeur = corps.get(champ);
        if (!(valeur instanceof String texte)) {
            throw erreur("Le champ '" + champ + "' est obligatoire au format yyyy-MM-dd");
        }
        try {
            return LocalDate.parse(texte.trim());
        } catch (DateTimeParseException e) {
            throw erreur("Le champ '" + champ + "' doit avoir le format yyyy-MM-dd");
        }
    }

    public static int parametre(String valeur, String nom, int defaut, int min, int max) {
        if (valeur == null || valeur.isBlank()) {
            return defaut;
        }
        try {
            int nombre = Integer.parseInt(valeur.trim());
            if (nombre < min || nombre > max) {
                throw erreur("Le paramètre '" + nom + "' doit être compris entre " + min + " et " + max);
            }
            return nombre;
        } catch (NumberFormatException e) {
            throw erreur("Le paramètre '" + nom + "' doit être un nombre entier");
        }
    }

    public static ResponseStatusException erreur(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
