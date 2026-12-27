package tn.miniprojet.orchestrateur.security;

import java.util.Set;

public record Identite(String sujet, Set<String> roles) {

    public static final String CLIENT = "CLIENT";
    public static final String ADMIN = "ADMIN";
    public static final Set<String> ROLES_CONNUS = Set.of(CLIENT, ADMIN);

    public boolean admin() {
        return roles.contains(ADMIN);
    }
}
