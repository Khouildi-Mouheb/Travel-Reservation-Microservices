package tn.miniprojet.paiement.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 30)
public class SimulationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(SimulationFilter.class);
    private static final long DELAI_MAX_MS = 30000;
    private static final Set<Integer> STATUTS_PERMIS = Set.of(500, 503, 504);

    private static final Pattern CHEMINS_SIMULES = Pattern.compile("/api/v1/(comptes/[^/]+/(debits|credits)|transactions/[^/]+/annulations)");

    private final boolean actif;

    public SimulationFilter(@Value("${paiement.simulation.enabled:false}") boolean actif) {
        this.actif = actif;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest requete) {
        return !actif || !CHEMINS_SIMULES.matcher(requete.getRequestURI()).matches();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest requete, HttpServletResponse reponse, FilterChain chaine)
            throws ServletException, IOException {
        String delai = requete.getHeader("X-Simulate-Delay-Ms");
        String statut = requete.getHeader("X-Simulate-Status");
        try {
            if (delai != null) {
                attendre(Math.min(Long.parseLong(delai.trim()), DELAI_MAX_MS));
            }
            if (statut != null) {
                int code = Integer.parseInt(statut.trim());
                if (!STATUTS_PERMIS.contains(code)) {
                    ProblemeJson.ecrire(requete, reponse, HttpStatus.BAD_REQUEST, "X-Simulate-Status doit valoir 500, 503 ou 504");
                    return;
                }
                log.warn("Panne simulée : réponse {}", code);
                if (code == 503) {
                    reponse.setHeader("Retry-After", "2");
                }
                ProblemeJson.ecrire(requete, reponse, HttpStatus.valueOf(code), "Panne simulée");
                return;
            }
        } catch (NumberFormatException e) {
            ProblemeJson.ecrire(requete, reponse, HttpStatus.BAD_REQUEST, "En-tête de simulation invalide");
            return;
        }
        chaine.doFilter(requete, reponse);
    }

    private void attendre(long millisecondes) {
        if (millisecondes <= 0) {
            return;
        }
        log.warn("Lenteur simulée : {} ms", millisecondes);
        try {
            Thread.sleep(millisecondes);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
