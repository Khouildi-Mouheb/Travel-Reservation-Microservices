package tn.miniprojet.orchestrateur.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JetonService {

    private static final Logger log = LoggerFactory.getLogger(JetonService.class);
    private static final String SECRET_PAR_DEFAUT = "dev-secret-jwt-change-me-0123456789";
    private static final Pattern SUJET_VALIDE = Pattern.compile("[A-Za-z0-9._-]{1,50}");
    private static final long TOLERANCE_SECONDES = 30;

    private final byte[] secret;
    private final String emetteur;
    private final String audience;
    private final long dureeSecondes;
    private final Clock clock;

    public JetonService(@Value("${security.jwt.secret:" + SECRET_PAR_DEFAUT + "}") String secret,
                        @Value("${security.jwt.issuer:tour-operator-orchestrateur}") String emetteur,
                        @Value("${security.jwt.audience:tour-operator-api}") String audience,
                        @Value("${security.jwt.ttl-seconds:900}") long dureeSecondes,
                        Clock clock) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        if (this.secret.length < 32) {
            throw new IllegalStateException("Le secret JWT doit faire au moins 32 octets");
        }
        if (SECRET_PAR_DEFAUT.equals(secret)) {
            log.warn("Le secret JWT par défaut est utilisé : définir la variable d'environnement JWT_SECRET");
        }
        this.emetteur = emetteur;
        this.audience = audience;
        this.dureeSecondes = dureeSecondes;
        this.clock = clock;
    }

    public long dureeSecondes() {
        return dureeSecondes;
    }

    public String emettre(String sujet, Set<String> roles) {
        Instant maintenant = clock.instant();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(emetteur)
                .subject(sujet)
                .audience(audience)
                .issueTime(Date.from(maintenant))
                .expirationTime(Date.from(maintenant.plusSeconds(dureeSecondes)))
                .jwtID(UUID.randomUUID().toString())
                .claim("roles", List.copyOf(roles))
                .build();
        try {
            SignedJWT jeton = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            jeton.sign(new MACSigner(secret));
            return jeton.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException("Impossible de signer le jeton", e);
        }
    }

    public Identite verifier(String texte) {
        try {
            SignedJWT jeton = SignedJWT.parse(texte);
            if (!JWSAlgorithm.HS256.equals(jeton.getHeader().getAlgorithm())) {
                throw new JetonInvalideException("algorithme refusé");
            }
            if (!jeton.verify(new MACVerifier(secret))) {
                throw new JetonInvalideException("signature invalide");
            }
            JWTClaimsSet claims = jeton.getJWTClaimsSet();
            if (!emetteur.equals(claims.getIssuer())) {
                throw new JetonInvalideException("émetteur invalide");
            }
            if (claims.getAudience() == null || !claims.getAudience().contains(audience)) {
                throw new JetonInvalideException("audience invalide");
            }
            Date expiration = claims.getExpirationTime();
            Instant limite = clock.instant().minusSeconds(TOLERANCE_SECONDES);
            if (expiration == null || !expiration.toInstant().isAfter(limite)) {
                throw new JetonInvalideException("jeton expiré");
            }
            Date emission = claims.getIssueTime();
            if (emission == null || emission.toInstant().isAfter(clock.instant().plusSeconds(TOLERANCE_SECONDES))) {
                throw new JetonInvalideException("date d'émission invalide");
            }
            String sujet = claims.getSubject();
            if (sujet == null || !SUJET_VALIDE.matcher(sujet).matches()) {
                throw new JetonInvalideException("sujet invalide");
            }
            List<String> brutes = claims.getStringListClaim("roles");
            Set<String> roles = new LinkedHashSet<>(brutes == null ? List.of() : brutes);
            if (roles.isEmpty() || !Identite.ROLES_CONNUS.containsAll(roles)) {
                throw new JetonInvalideException("rôles invalides");
            }
            return new Identite(sujet, roles);
        } catch (ParseException | JOSEException | RuntimeException e) {
            if (e instanceof JetonInvalideException invalide) {
                throw invalide;
            }
            throw new JetonInvalideException("jeton illisible");
        }
    }
}
