package tn.miniprojet.paiement.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class Etag {

    public static final int SANS_CONDITION = 0;
    private static final int INCONNUE = -1;

    private Etag() {
    }

    public static String de(String id, int version) {
        return "\"" + id + "-" + version + "\"";
    }

    public static int versionAttendue(String ifMatch, String id) {
        if (ifMatch == null || "*".equals(ifMatch.trim())) {
            return SANS_CONDITION;
        }
        String recu = ifMatch.trim();
        String version = recu.replaceFirst(".*-", "").replace("\"", "");
        if (!version.matches("[1-9][0-9]{0,8}") || !recu.equals(de(id, Integer.parseInt(version)))) {
            return INCONNUE;
        }
        return Integer.parseInt(version);
    }

    public static void verifier(int attendue, int actuelle) {
        if (attendue != SANS_CONDITION && attendue != actuelle) {
            throw perimee();
        }
    }

    public static ResponseStatusException perimee() {
        return new ResponseStatusException(HttpStatus.PRECONDITION_FAILED, "La ressource a été modifiée");
    }
}
