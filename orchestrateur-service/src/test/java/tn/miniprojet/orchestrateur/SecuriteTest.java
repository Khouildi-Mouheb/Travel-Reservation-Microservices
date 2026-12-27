package tn.miniprojet.orchestrateur;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tn.miniprojet.orchestrateur.security.JetonService;
import tn.miniprojet.orchestrateur.security.LimiteurTentatives;

@SpringBootTest(properties = {
        "orchestrateur.vol.url=http://vol.test",
        "orchestrateur.hotel.url=http://hotel.test",
        "orchestrateur.paiement.url=http://paiement.test",
        "orchestrateur.reconciliation.interval-ms=3600000"})
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import(ConfigDeTest.class)
@org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
class SecuriteTest {

    private static final String SECRET = "dev-secret-jwt-change-me-0123456789";
    private static final String EMETTEUR = "tour-operator-orchestrateur";
    private static final String AUDIENCE = "tour-operator-api";

    @Autowired
    MockMvc mvc;
    @Autowired
    JetonService jetons;
    @Autowired
    MutableClock horloge;
    @Autowired
    LimiteurTentatives limiteur;

    @BeforeEach
    void preparer() {
        horloge.fixer(ConfigDeTest.DEPART);
        limiteur.vider();
    }

    private ResultActions connexion(String identifiant, String secret) throws Exception {
        return mvc.perform(post("/auth/token").contentType(MediaType.APPLICATION_JSON)
                .content("{\"clientId\":\"" + identifiant + "\",\"clientSecret\":\"" + secret + "\"}"));
    }

    private String obtenirJeton(String identifiant, String secret) throws Exception {
        String corps = connexion(identifiant, secret).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(corps, "$.access_token");
    }

    private ResultActions lister(String jeton) throws Exception {
        return mvc.perform(get("/sejours").header("Authorization", "Bearer " + jeton));
    }

    private String fabriquer(String emetteur, String audience, Instant expiration, List<String> roles, String secret) throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder().issuer(emetteur).subject("client-demo").audience(audience)
                .issueTime(Date.from(ConfigDeTest.DEPART)).expirationTime(Date.from(expiration)).jwtID("t-1")
                .claim("roles", roles).build();
        SignedJWT jeton = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jeton.sign(new MACSigner(secret.getBytes(StandardCharsets.UTF_8)));
        return jeton.serialize();
    }

    @Test
    void obtentionDUnJetonAvecLesBonnesInformations() throws Exception {
        String corps = connexion("client-demo", "Demo-Client-1").andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("Pragma", "no-cache"))
                .andExpect(jsonPath("$.token_type").value("Bearer"))
                .andExpect(jsonPath("$.expires_in").value(900)).andReturn().getResponse().getContentAsString();
        String texte = JsonPath.read(corps, "$.access_token");
        JWTClaimsSet claims = SignedJWT.parse(texte).getJWTClaimsSet();
        assertEquals("client-demo", claims.getSubject());
        assertEquals(EMETTEUR, claims.getIssuer());
        assertEquals(List.of(AUDIENCE), claims.getAudience());
        assertEquals(List.of("CLIENT"), claims.getStringListClaim("roles"));
        assertEquals(Date.from(ConfigDeTest.DEPART.plusSeconds(900)), claims.getExpirationTime());
        assertTrue(claims.getJWTID() != null && !claims.getJWTID().isBlank());
        lister(texte).andExpect(status().isOk());
    }

    @Test
    void mauvaisSecretEtClientInconnuDonnentLaMemeReponse() throws Exception {
        String mauvaisSecret = connexion("client-demo", "faux").andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();
        String inconnu = connexion("personne", "faux").andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();
        assertEquals((String) JsonPath.read(mauvaisSecret, "$.detail"), JsonPath.read(inconnu, "$.detail"));
        assertEquals("Identifiants invalides", JsonPath.read(inconnu, "$.detail"));
    }

    @Test
    void corpsDeConnexionInvalide() throws Exception {
        mvc.perform(post("/auth/token").contentType(MediaType.APPLICATION_JSON).content("{\"clientId\":\"x\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/auth/token").contentType(MediaType.TEXT_PLAIN).content("x")).andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void limitationDesTentativesPuisDeblocageApresLaFenetre() throws Exception {
        for (int i = 0; i < 5; i++) {
            connexion("client-autre", "faux").andExpect(status().isUnauthorized());
        }
        connexion("client-autre", "Demo-Autre-2").andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"));
        horloge.avancer(Duration.ofSeconds(61));
        connexion("client-autre", "Demo-Autre-2").andExpect(status().isOk());
    }

    @Test
    void sejoursSansJetonDonne401AvecWwwAuthenticate() throws Exception {
        mvc.perform(get("/sejours")).andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"));
    }

    @Test
    void signatureFalsifieeRefusee() throws Exception {
        String faux = fabriquer(EMETTEUR, AUDIENCE, ConfigDeTest.DEPART.plusSeconds(600), List.of("CLIENT"),
                "un-autre-secret-de-plus-de-32-octets-xyz");
        lister(faux).andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer error=\"invalid_token\""));
        String valide = jetons.emettre("client-demo", Set.of("CLIENT"));
        String[] parties = valide.split("\\.");
        String altere = parties[0] + "." + parties[1] + "." + parties[2].substring(0, parties[2].length() - 2) + "AA";
        lister(altere).andExpect(status().isUnauthorized());
    }

    @Test
    void jetonExpireRefuse() throws Exception {
        String jeton = jetons.emettre("client-demo", Set.of("CLIENT"));
        lister(jeton).andExpect(status().isOk());
        horloge.avancer(Duration.ofSeconds(900 + 31));
        lister(jeton).andExpect(status().isUnauthorized());
    }

    @Test
    void mauvaiseAudienceEtMauvaisEmetteurRefuses() throws Exception {
        lister(fabriquer(EMETTEUR, "autre-api", ConfigDeTest.DEPART.plusSeconds(600), List.of("CLIENT"), SECRET))
                .andExpect(status().isUnauthorized());
        lister(fabriquer("pirate", AUDIENCE, ConfigDeTest.DEPART.plusSeconds(600), List.of("CLIENT"), SECRET))
                .andExpect(status().isUnauthorized());
        lister(fabriquer(EMETTEUR, AUDIENCE, ConfigDeTest.DEPART.plusSeconds(600), List.of("SUPER"), SECRET))
                .andExpect(status().isUnauthorized());
        lister(fabriquer(EMETTEUR, AUDIENCE, ConfigDeTest.DEPART.plusSeconds(600), List.of("CLIENT"), SECRET))
                .andExpect(status().isOk());
    }

    @Test
    void jetonSansSignatureAlgNoneRefuse() throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder().issuer(EMETTEUR).subject("admin-demo").audience(AUDIENCE)
                .issueTime(Date.from(ConfigDeTest.DEPART)).expirationTime(Date.from(ConfigDeTest.DEPART.plusSeconds(600)))
                .claim("roles", List.of("ADMIN")).build();
        String sansSignature = new PlainJWT(claims).serialize();
        assertFalse(sansSignature.isBlank());
        lister(sansSignature).andExpect(status().isUnauthorized());
    }

    @Test
    void autoriseParRoleEtProprietaireAvecDeVraisJetons() throws Exception {
        String client = obtenirJeton("client-demo", "Demo-Client-1");
        String autre = obtenirJeton("client-autre", "Demo-Autre-2");
        String admin = obtenirJeton("admin-demo", "Demo-Admin-3");
        String demande = "{\"volId\":1,\"nombrePlaces\":1,\"chambreId\":1,\"nombreChambres\":1,"
                + "\"dateDebut\":\"2027-07-14\",\"dateFin\":\"2027-07-16\",\"compteNumero\":\"C-001\"}";
        mvc.perform(post("/sejours").header("Authorization", "Bearer " + admin).header("Idempotency-Key", "adm-1")
                .contentType(MediaType.APPLICATION_JSON).content(demande)).andExpect(status().isForbidden());
        lister(client).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        lister(autre).andExpect(status().isOk());
        lister(admin).andExpect(status().isOk());
    }

    @Test
    void leJetonNApparaitJamaisDansLesLogs(org.springframework.boot.test.system.CapturedOutput sortie) throws Exception {
        String jeton = jetons.emettre("client-demo", Set.of("CLIENT"));
        lister(jeton + "x").andExpect(status().isUnauthorized());
        connexion("client-demo", "Demo-Client-1").andExpect(status().isOk());
        assertFalse(sortie.getAll().contains(jeton));
        assertFalse(sortie.getAll().contains("Demo-Client-1"));
    }
}
