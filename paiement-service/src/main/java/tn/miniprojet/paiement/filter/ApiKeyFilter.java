package tn.miniprojet.paiement.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class ApiKeyFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ApiKeyFilter.class);
    private static final String CLE_PAR_DEFAUT = "dev-key-change-me";

    private final byte[] cleAttendue;

    public ApiKeyFilter(@Value("${security.api-key:dev-key-change-me}") String cle) {
        this.cleAttendue = cle.getBytes(StandardCharsets.UTF_8);
        if (CLE_PAR_DEFAUT.equals(cle)) {
            log.warn("La clé d'API par défaut est utilisée : définir la variable d'environnement API_KEY");
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest requete) {
        String chemin = requete.getRequestURI();
        return "GET".equals(requete.getMethod())
                && ("/swagger-ui.html".equals(chemin) || "/openapi.yaml".equals(chemin) || chemin.startsWith("/swagger-ui/") || chemin.startsWith("/v3/api-docs"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest requete, HttpServletResponse reponse, FilterChain chaine)
            throws ServletException, IOException {
        String fournie = requete.getHeader("X-API-Key");
        if (fournie == null || !MessageDigest.isEqual(cleAttendue, fournie.getBytes(StandardCharsets.UTF_8))) {
            log.warn("Requête refusée : clé d'API absente ou invalide ({} {})", requete.getMethod(), requete.getRequestURI());
            reponse.setHeader("WWW-Authenticate", "ApiKey");
            ProblemeJson.ecrire(requete, reponse, HttpStatus.UNAUTHORIZED, "Clé d'API absente ou invalide");
            return;
        }
        chaine.doFilter(requete, reponse);
    }
}
