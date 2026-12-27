package tn.miniprojet.orchestrateur.security;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/** Vérifie les identifiants et émet un jeton JWT valable 15 minutes. */
@Service
public class Jetons {

    public static final int DUREE_SECONDES = 900;
    static final String EMETTEUR = "tour-operator-orchestrateur";

    private final ClientsConfig config;
    private final JwtEncoder encodeur;
    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder();
    private final String hashFactice = bcrypt.encode("inconnu");

    public Jetons(ClientsConfig config, JwtEncoder encodeur) {
        this.config = config;
        this.encodeur = encodeur;
    }

    public Optional<String> creer(String clientId, String secret) {
        var compte = config.clients().get(clientId);
        // Même durée de calcul pour un client inconnu : on ne révèle pas quels comptes existent
        boolean correct = bcrypt.matches(secret, compte == null ? hashFactice : compte.secretHash());
        if (compte == null || !correct) {
            return Optional.empty();
        }
        Instant maintenant = Instant.now();
        var contenu = JwtClaimsSet.builder().issuer(EMETTEUR).subject(clientId).issuedAt(maintenant)
                .expiresAt(maintenant.plusSeconds(DUREE_SECONDES)).claim("roles", List.of(compte.role())).build();
        var entete = JwsHeader.with(MacAlgorithm.HS256).build();
        return Optional.of(encodeur.encode(JwtEncoderParameters.from(entete, contenu)).getTokenValue());
    }
}
