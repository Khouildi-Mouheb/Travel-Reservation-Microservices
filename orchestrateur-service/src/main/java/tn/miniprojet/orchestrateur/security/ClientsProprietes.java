package tn.miniprojet.orchestrateur.security;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "security")
public class ClientsProprietes {

    private Map<String, Compte> clients = new HashMap<>();

    public Map<String, Compte> getClients() {
        return clients;
    }

    public void setClients(Map<String, Compte> clients) {
        this.clients = clients;
    }

    public static class Compte {

        private String secretHash;
        private List<String> roles = new ArrayList<>();

        public String getSecretHash() {
            return secretHash;
        }

        public void setSecretHash(String secretHash) {
            this.secretHash = secretHash;
        }

        public List<String> getRoles() {
            return roles;
        }

        public void setRoles(List<String> roles) {
            this.roles = roles;
        }
    }
}
