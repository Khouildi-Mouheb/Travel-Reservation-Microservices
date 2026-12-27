package tn.miniprojet.orchestrateur;

import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tn.miniprojet.orchestrateur.client.Reponse;
import tn.miniprojet.orchestrateur.client.ServiceClient;
import tn.miniprojet.orchestrateur.model.Sejour;
import tn.miniprojet.orchestrateur.model.Statut;
import tn.miniprojet.orchestrateur.repository.EtapeSejourRepository;
import tn.miniprojet.orchestrateur.repository.SejourRepository;
import tn.miniprojet.orchestrateur.security.Jetons;
import tn.miniprojet.orchestrateur.service.Reprise;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SejourTest {

    private static final String DEMANDE = """
            {"volId":1,"nombrePlaces":2,"chambreId":5,"nombreChambres":1,
             "dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-001"}""";

    @Autowired MockMvc mvc;
    @Autowired SejourRepository sejours;
    @Autowired EtapeSejourRepository etapes;
    @Autowired Reprise reprise;
    @Autowired Jetons jetons;
    @MockitoBean ServiceClient client;

    /** Réponses des faux services : "SERVICE chemin" -> réponse. Tout réussit par défaut. */
    private final Map<String, Reponse> reponses = new HashMap<>();
    private final List<String> appels = Collections.synchronizedList(new ArrayList<>());

    @BeforeEach
    void preparer() {
        etapes.deleteAll();
        sejours.deleteAll();
        programmer("VOL /vols/1", 200, Map.of("dateDepart", "2027-07-14T08:30:00.000Z"));
        programmer("VOL /reservations", 201, Map.of("id", "rv", "montantTotal", 501.5));
        programmer("HOTEL /reservations", 201, Map.of("id", "rh", "montantTotal", 400));
        programmer("PAIEMENT /comptes/C-001/debits", 201, Map.of("id", "tx"));
        for (String chemin : List.of("VOL /reservations/rv/", "HOTEL /reservations/rh/", "PAIEMENT /transactions/tx/")) {
            programmer(chemin + "confirmations", 200, Map.of());
            programmer(chemin + "annulations", 200, Map.of());
        }
        when(client.get(any(), any())).thenAnswer(i -> repondre(i.getArgument(0) + " " + i.getArgument(1)));
        when(client.post(any(), any(), any(), any())).thenAnswer(i -> repondre(i.getArgument(0) + " " + i.getArgument(1)));
    }

    private void programmer(String appel, int statut, Map<String, Object> corps) {
        reponses.put(appel, new Reponse(statut, corps, 1, 10));
    }

    private Reponse repondre(String appel) {
        appels.add(appel);
        return reponses.get(appel);
    }

    private String jeton(String client, String secret) {
        return "Bearer " + jetons.creer(client, secret).orElseThrow();
    }

    private String client() {
        return jeton("client-demo", "Demo-Client-1");
    }

    private String autre() {
        return jeton("client-autre", "Demo-Autre-2");
    }

    private String admin() {
        return jeton("admin-demo", "Demo-Admin-3");
    }

    private ResultActions reserver(String jeton, String cle, String corps) throws Exception {
        return mvc.perform(post("/api/v1/sejours").header("Authorization", jeton).header("Idempotency-Key", cle)
                .contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    private Sejour seul() {
        assertEquals(1, sejours.count());
        return sejours.findAll().get(0);
    }

    private List<String> annulations() {
        return appels.stream().filter(a -> a.endsWith("/annulations")).toList();
    }

    @Test
    void sejourConfirme() throws Exception {
        reserver(client(), "k", DEMANDE).andExpect(status().isCreated()).andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.statut").value("CONFIRME"))
                .andExpect(jsonPath("$.montantTotal").value(901.5));
        assertEquals(List.of("VOL /vols/1", "VOL /reservations", "HOTEL /reservations", "PAIEMENT /comptes/C-001/debits",
                "VOL /reservations/rv/confirmations", "HOTEL /reservations/rh/confirmations"), appels);
        mvc.perform(get("/api/v1/sejours/" + seul().id + "/journal").header("Authorization", client()))
                .andExpect(jsonPath("$.length()").value(6)).andExpect(jsonPath("$[0].dureeMs").value(10));
    }

    @Test
    void volComplet() throws Exception {
        programmer("VOL /reservations", 409, Map.of("detail", "Plus de places"));
        reserver(client(), "k", DEMANDE).andExpect(status().isConflict())
                .andExpect(jsonPath("$.cause").value("VOL_COMPLET")).andExpect(jsonPath("$.detail").value("Plus de places"));
        assertEquals(List.of(), annulations());
    }

    @Test
    void chambreCompleteAnnuleLeVol() throws Exception {
        programmer("HOTEL /reservations", 409, Map.of());
        reserver(client(), "k", DEMANDE).andExpect(status().isConflict())
                .andExpect(jsonPath("$.cause").value("CHAMBRE_COMPLETE"));
        assertEquals(List.of("VOL /reservations/rv/annulations"), annulations());
    }

    @Test
    void soldeInsuffisantAnnuleHotelPuisVol() throws Exception {
        programmer("PAIEMENT /comptes/C-001/debits", 409, Map.of("detail", "Solde insuffisant"));
        reserver(client(), "k", DEMANDE).andExpect(status().isConflict())
                .andExpect(jsonPath("$.cause").value("SOLDE_INSUFFISANT"));
        assertEquals(List.of("HOTEL /reservations/rh/annulations", "VOL /reservations/rv/annulations"), annulations());
        assertEquals(Statut.ECHEC, seul().statut);
    }

    @Test
    void confirmationRefuseeRembourseEtAnnuleTout() throws Exception {
        programmer("HOTEL /reservations/rh/confirmations", 409, Map.of());
        reserver(client(), "k", DEMANDE).andExpect(status().isConflict())
                .andExpect(jsonPath("$.cause").value("RESERVATION_EXPIREE"));
        assertEquals(3, annulations().size());
    }

    @Test
    void datesIncoherentes() throws Exception {
        programmer("VOL /vols/1", 200, Map.of("dateDepart", "2027-07-15T08:30:00.000Z"));
        reserver(client(), "k", DEMANDE).andExpect(status().isConflict())
                .andExpect(jsonPath("$.cause").value("DATES_INCOHERENTES"));
    }

    @Test
    void hotelEnPanne() throws Exception {
        programmer("HOTEL /reservations", 0, Map.of());
        reserver(client(), "k", DEMANDE).andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "5"))
                .andExpect(jsonPath("$.cause").value("SERVICE_INDISPONIBLE"));
        assertEquals(1, annulations().size());
    }

    @Test
    void paiementSansReponsePuisReprise() throws Exception {
        programmer("PAIEMENT /comptes/C-001/debits", 0, Map.of());
        reserver(client(), "k", DEMANDE).andExpect(status().isAccepted())
                .andExpect(jsonPath("$.statut").value("A_VERIFIER"));
        assertEquals(List.of(), annulations());

        programmer("PAIEMENT /comptes/C-001/debits", 200, Map.of("id", "tx"));
        appels.clear();
        reprise.reprendre();
        assertEquals(Statut.CONFIRME, seul().statut);
        assertEquals("PAIEMENT /comptes/C-001/debits", appels.get(0)); // vol et hôtel ne sont pas réservés deux fois
    }

    @Test
    void confirmationSansReponsePuisReprise() throws Exception {
        programmer("VOL /reservations/rv/confirmations", 503, Map.of());
        reserver(client(), "k", DEMANDE).andExpect(status().isAccepted())
                .andExpect(jsonPath("$.statut").value("EN_COURS"));
        programmer("VOL /reservations/rv/confirmations", 200, Map.of());
        appels.clear();
        reprise.reprendre();
        assertEquals(Statut.CONFIRME, seul().statut);
        assertEquals(2, appels.size()); // pas de second débit
    }

    @Test
    void uneAnnulationNonFaiteNEstJamaisMarqueeTerminee() throws Exception {
        programmer("HOTEL /reservations/rh/confirmations", 409, Map.of());
        programmer("VOL /reservations/rv/annulations", 401, Map.of()); // mauvaise clé d'API
        reserver(client(), "k", DEMANDE).andExpect(status().isAccepted())
                .andExpect(jsonPath("$.statut").value("COMPENSATION_INCOMPLETE"));

        programmer("VOL /reservations/rv/annulations", 200, Map.of());
        reprise.reprendre();
        assertEquals(Statut.ECHEC, seul().statut);
        assertEquals("RESERVATION_EXPIREE", seul().cause);
    }

    @Test
    void annulationParLeClient() throws Exception {
        reserver(client(), "k", DEMANDE);
        String url = "/api/v1/sejours/" + seul().id + "/annulations";
        mvc.perform(post(url).header("Authorization", autre())).andExpect(status().isForbidden());
        for (int i = 0; i < 2; i++) {
            mvc.perform(post(url).header("Authorization", client())).andExpect(status().isOk())
                    .andExpect(jsonPath("$.statut").value("ANNULE"));
        }
        assertEquals(3, annulations().size()); // la seconde demande ne refait rien
    }

    @Test
    void unSejourEnEchecNeSAnnulePas() throws Exception {
        programmer("VOL /reservations", 409, Map.of());
        reserver(client(), "k", DEMANDE);
        mvc.perform(post("/api/v1/sejours/" + seul().id + "/annulations").header("Authorization", client()))
                .andExpect(status().isConflict());
    }

    @Test
    void idempotence() throws Exception {
        reserver(client(), "k", DEMANDE).andExpect(status().isCreated());
        appels.clear();
        reserver(client(), "k", DEMANDE).andExpect(status().isOk());
        reserver(client(), "k", DEMANDE.replace("\"nombrePlaces\":2", "\"nombrePlaces\":3"))
                .andExpect(status().isUnprocessableContent());
        assertEquals(List.of(), appels);
        reserver(autre(), "k", DEMANDE).andExpect(status().isCreated()); // une clé est propre à son client
    }

    @Test
    void demandesInvalides() throws Exception {
        for (String corps : List.of("{}", "pas du json", DEMANDE.replace("\"nombrePlaces\":2", "\"nombrePlaces\":\"2\""),
                DEMANDE.replace("2027-07-16", "2027-07-14"), DEMANDE.replace("C-001", "../x"))) {
            reserver(client(), "k", corps).andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/v1/sejours").header("Authorization", client()).contentType(MediaType.APPLICATION_JSON)
                .content(DEMANDE)).andExpect(status().isBadRequest());
        assertEquals(0, sejours.count());
    }

    @Test
    void securite() throws Exception {
        mvc.perform(get("/api/v1/sejours")).andExpect(status().isUnauthorized())
                .andExpect(header().exists("X-Correlation-ID")).andExpect(header().exists("WWW-Authenticate"));
        String jeton = client();
        String falsifie = jeton.substring(0, jeton.lastIndexOf('.') + 1) + "AAAA";
        mvc.perform(get("/api/v1/sejours").header("Authorization", falsifie)).andExpect(status().isUnauthorized());
        reserver(admin(), "k", DEMANDE).andExpect(status().isForbidden());
        reserver(client(), "k", DEMANDE);
        String url = "/api/v1/sejours/" + seul().id;
        mvc.perform(get(url).header("Authorization", autre())).andExpect(status().isForbidden());
        mvc.perform(get(url).header("Authorization", admin())).andExpect(status().isOk());
        mvc.perform(get("/api/v1/sejours").header("Authorization", autre())).andExpect(header().string("X-Total-Count", "0"));
        mvc.perform(get("/api/v1/sejours?statut=CONFIRME").header("Authorization", admin()))
                .andExpect(header().string("X-Total-Count", "1"));
    }

    @Test
    void connexion() throws Exception {
        String corps = "{\"clientId\":\"client-demo\",\"clientSecret\":\"%s\"}";
        mvc.perform(post("/api/v1/auth/token").contentType(MediaType.APPLICATION_JSON).content(corps.formatted("Demo-Client-1")))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.expires_in").value(900));
        mvc.perform(post("/api/v1/auth/token").contentType(MediaType.APPLICATION_JSON).content(corps.formatted("faux")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void metriques() throws Exception {
        reserver(client(), "k1", DEMANDE);
        programmer("VOL /reservations", 409, Map.of());
        reserver(client(), "k2", DEMANDE);
        mvc.perform(get("/api/v1/metriques").header("Authorization", client())).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/metriques").header("Authorization", admin())).andExpect(status().isOk())
                .andExpect(jsonPath("$.sejours[?(@.statut=='ECHEC')].cause").value(hasItem("VOL_COMPLET")))
                .andExpect(jsonPath("$.etapes[?(@.etape=='VOL_RESERVER')].appels").value(hasItem(2)))
                .andExpect(jsonPath("$.etapes[?(@.etape=='VOL_RESERVER')].refus").value(hasItem(1)));
    }

    @Test
    void documentationPublique() throws Exception {
        mvc.perform(get("/openapi.yaml")).andExpect(status().isOk());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }

    @Test
    void etagEtModificationConditionnelle() throws Exception {
        reserver(client(), "k", DEMANDE);
        String url = "/api/v1/sejours/" + seul().id;
        String etag = mvc.perform(get(url).header("Authorization", client())).andReturn().getResponse().getHeader("ETag");
        assertEquals("\"" + seul().id + "-" + seul().version + "\"", etag);
        mvc.perform(get(url).header("Authorization", client()).header("If-None-Match", etag)).andExpect(status().isNotModified());
        reserver(client(), "k", DEMANDE).andExpect(header().string("ETag", etag)); // un rejeu ne change pas la version

        mvc.perform(post(url + "/annulations").header("Authorization", client()).header("If-Match", "\"perime\""))
                .andExpect(status().isPreconditionFailed());
        assertEquals(List.of(), annulations());
        String nouveau = mvc.perform(post(url + "/annulations").header("Authorization", client()).header("If-Match", etag))
                .andExpect(status().isOk()).andReturn().getResponse().getHeader("ETag");
        assertNotEquals(etag, nouveau);
        mvc.perform(post(url + "/annulations").header("Authorization", client()).header("If-Match", etag))
                .andExpect(status().isPreconditionFailed());
    }

    @Test
    void deuxAnnulationsSimultaneesUneSeuleReussit() throws Exception {
        reserver(client(), "k", DEMANDE);
        String url = "/api/v1/sejours/" + seul().id;
        String jeton = client();
        String etag = mvc.perform(get(url).header("Authorization", jeton)).andReturn().getResponse().getHeader("ETag");
        appels.clear();
        try (var executeur = Executors.newFixedThreadPool(2)) {
            Callable<Integer> annuler = () -> mvc.perform(post(url + "/annulations").header("Authorization", jeton)
                    .header("If-Match", etag)).andReturn().getResponse().getStatus();
            var resultats = executeur.invokeAll(List.of(annuler, annuler));
            assertEquals(List.of(200, 412), Stream.of(resultats.get(0).get(), resultats.get(1).get()).sorted().toList());
        }
        assertEquals(3, annulations().size());
    }
}
