package tn.miniprojet.orchestrateur.filter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;

public final class ProblemeJson {

    private ProblemeJson() {
    }

    public static void ecrire(HttpServletRequest requete, HttpServletResponse reponse, HttpStatus statut, String detail)
            throws IOException {
        String corps = "{\"type\":\"about:blank\",\"title\":\"" + echapper(statut.getReasonPhrase())
                + "\",\"status\":" + statut.value()
                + ",\"detail\":\"" + echapper(detail)
                + "\",\"instance\":\"" + echapper(requete.getRequestURI()) + "\"}";
        reponse.setStatus(statut.value());
        reponse.setContentType("application/problem+json");
        reponse.setCharacterEncoding(StandardCharsets.UTF_8.name());
        reponse.getWriter().write(corps);
    }

    private static String echapper(String texte) {
        return texte.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
