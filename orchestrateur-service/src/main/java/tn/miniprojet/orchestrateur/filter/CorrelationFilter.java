package tn.miniprojet.orchestrateur.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class CorrelationFilter extends OncePerRequestFilter {

    private static final Pattern VALIDE = Pattern.compile("[A-Za-z0-9._-]{1,64}");

    @Override
    protected void doFilterInternal(HttpServletRequest requete, HttpServletResponse reponse, FilterChain chaine)
            throws ServletException, IOException {
        String recu = requete.getHeader("X-Correlation-ID");
        String identifiant = recu != null && VALIDE.matcher(recu).matches() ? recu : UUID.randomUUID().toString();
        MDC.put("correlationId", identifiant);
        reponse.setHeader("X-Correlation-ID", identifiant);
        try {
            chaine.doFilter(requete, reponse);
        } finally {
            MDC.remove("correlationId");
        }
    }
}
