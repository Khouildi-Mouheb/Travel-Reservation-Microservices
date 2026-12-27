package tn.miniprojet.orchestrateur.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tn.miniprojet.orchestrateur.filter.ProblemeJson;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class JwtFilter extends OncePerRequestFilter {

    public static final String ATTRIBUT = "identite";

    private static final Logger log = LoggerFactory.getLogger(JwtFilter.class);
    private static final String PREFIXE = "Bearer ";

    private final JetonService jetons;

    public JwtFilter(JetonService jetons) {
        this.jetons = jetons;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest requete) {
        String chemin = requete.getRequestURI();
        return !("/sejours".equals(chemin) || chemin.startsWith("/sejours/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest requete, HttpServletResponse reponse, FilterChain chaine)
            throws ServletException, IOException {
        String entete = requete.getHeader("Authorization");
        if (entete == null || !entete.startsWith(PREFIXE)) {
            log.warn("Requête refusée : jeton absent ({} {})", requete.getMethod(), requete.getRequestURI());
            reponse.setHeader("WWW-Authenticate", "Bearer");
            ProblemeJson.ecrire(requete, reponse, HttpStatus.UNAUTHORIZED, "Authentification requise");
            return;
        }
        try {
            Identite identite = jetons.verifier(entete.substring(PREFIXE.length()).trim());
            requete.setAttribute(ATTRIBUT, identite);
        } catch (JetonInvalideException e) {
            log.warn("Requête refusée : jeton invalide ({} {}) : {}", requete.getMethod(), requete.getRequestURI(), e.getMessage());
            reponse.setHeader("WWW-Authenticate", "Bearer error=\"invalid_token\"");
            ProblemeJson.ecrire(requete, reponse, HttpStatus.UNAUTHORIZED, "Jeton invalide ou expiré");
            return;
        }
        chaine.doFilter(requete, reponse);
    }
}
