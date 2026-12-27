package tn.miniprojet.orchestrateur.security;

import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Secret JWT et comptes de démonstration lus dans application.properties. */
@ConfigurationProperties("security")
public record ClientsConfig(String jwtSecret, Map<String, Compte> clients) {

    public record Compte(String secretHash, String role) {
    }
}
