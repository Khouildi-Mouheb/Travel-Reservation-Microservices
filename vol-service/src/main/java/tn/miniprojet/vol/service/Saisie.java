package tn.miniprojet.vol.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class Saisie {

    private Saisie() {
    }

    public static String texte(Map<String, Object> corps, String champ, int max) {
        Object valeur = corps.get(champ);
        if (!(valeur instanceof String texte) || texte.isBlank()) {
            throw erreur("Le champ '" + champ + "' est obligatoire et doit être un texte non vide");
        }
        String propre = texte.trim();
        if (propre.length() > max) {
            throw erreur("Le champ '" + champ + "' ne doit pas dépasser " + max + " caractères");
        }
        return propre;
    }

    public static int entier(Map<String, Object> corps, String champ, int min, int max) {
        return (int) entierLong(corps, champ, min, max);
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

    public static BigDecimal decimal(Map<String, Object> corps, String champ, BigDecimal max) {
        Object valeur = corps.get(champ);
        if (!(valeur instanceof Number)) {
            throw erreur("Le champ '" + champ + "' est obligatoire et doit être un nombre");
        }
        BigDecimal nombre = new BigDecimal(valeur.toString());
        if (nombre.signum() <= 0) {
            throw erreur("Le champ '" + champ + "' doit être strictement positif");
        }
        if (nombre.compareTo(max) > 0) {
            throw erreur("Le champ '" + champ + "' ne doit pas dépasser " + max.toPlainString());
        }
        if (nombre.stripTrailingZeros().scale() > 3) {
            throw erreur("Le champ '" + champ + "' ne doit pas avoir plus de 3 décimales");
        }
        return nombre.setScale(3);
    }

    public static LocalDateTime dateHeure(Map<String, Object> corps, String champ) {
        Object valeur = corps.get(champ);
        if (!(valeur instanceof String texte)) {
            throw erreur("Le champ '" + champ + "' est obligatoire au format ISO-8601, par exemple 2027-07-14T08:30:00Z");
        }
        try {
            return OffsetDateTime.parse(texte.trim()).withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
        } catch (DateTimeParseException e) {
            throw erreur("Le champ '" + champ + "' doit avoir le format ISO-8601, par exemple 2027-07-14T08:30:00Z");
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
