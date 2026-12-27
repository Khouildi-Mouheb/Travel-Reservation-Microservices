package tn.miniprojet.hotel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tn.miniprojet.hotel.model.Chambre;
import tn.miniprojet.hotel.repository.ChambreRepository;
import tn.miniprojet.hotel.repository.ReservationHotelRepository;
import tn.miniprojet.hotel.service.ReservationService;

@SpringBootTest(properties = "hotel.expiry.interval-ms=3600000")
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import(HorlogeDeTest.class)
class ReservationHotelTest {

    private static final String CLE_API = "dev-key-change-me";

    @Autowired
    MockMvc mvc;
    @Autowired
    ChambreRepository chambres;
    @Autowired
    ReservationHotelRepository reservations;
    @Autowired
    ReservationService service;
    @Autowired
    MutableClock horloge;

    @BeforeEach
    void preparer() {
        horloge.fixer(HorlogeDeTest.DEPART);
        reservations.deleteAll();
        chambres.deleteAll();
    }

    private Chambre chambre(int total, String prix) {
        Chambre chambre = new Chambre();
        chambre.setType("Double");
        chambre.setCapacite(2);
        chambre.setNombreTotal(total);
        chambre.setPrix(new BigDecimal(prix));
        return chambres.save(chambre);
    }

    private ResultActions appeler(MockHttpServletRequestBuilder requete) throws Exception {
        return mvc.perform(requete.header("X-API-Key", CLE_API));
    }

    private ResultActions reserver(String cle, long chambreId, int nombre, String debut, String fin) throws Exception {
        String json = "{\"chambreId\":" + chambreId + ",\"nombre\":" + nombre
                + ",\"dateDebut\":\"" + debut + "\",\"dateFin\":\"" + fin + "\"}";
        return appeler(post("/api/v1/reservations").header("Idempotency-Key", cle)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private String identifiant(ResultActions resultat) throws Exception {
        return JsonPath.read(resultat.andReturn().getResponse().getContentAsString(), "$.id");
    }

    @Test
    void reservationReussie() throws Exception {
        Chambre chambre = chambre(2, "100.000");
        reserver("k1", chambre.getId(), 1, "2027-07-14", "2027-07-16")
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.statut").value("EN_ATTENTE"))
                .andExpect(jsonPath("$.montantTotal").value(200.0))
                .andExpect(jsonPath("$.nuits").value(2))
                .andExpect(jsonPath("$.cleIdempotence").doesNotExist())
                .andExpect(jsonPath("$.empreinte").doesNotExist())
                .andExpect(jsonPath("$.expireA").value("2027-06-01T10:10:00.000Z"));
        appeler(get("/api/v1/chambres/" + chambre.getId() + "/disponibilites").param("debut", "2027-07-14").param("fin", "2027-07-16"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nuit").value("2027-07-14"))
                .andExpect(jsonPath("$[0].reservees").value(1))
                .andExpect(jsonPath("$[0].disponibles").value(1))
                .andExpect(jsonPath("$[1].reservees").value(1));
    }

    @Test
    void montantEgalPrixFoisNombreFoisNuits() throws Exception {
        Chambre chambre = chambre(5, "80.500");
        reserver("k1", chambre.getId(), 2, "2027-07-10", "2027-07-13")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.montantTotal").value(483.0));
    }

    @Test
    void chambreCompleUneNuitMaisLibreUneAutre() throws Exception {
        Chambre chambre = chambre(1, "100.000");
        reserver("k1", chambre.getId(), 1, "2027-07-14", "2027-07-15").andExpect(status().isCreated());
        reserver("k2", chambre.getId(), 1, "2027-07-14", "2027-07-15")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Chambre complète la nuit du 2027-07-14"));
        reserver("k3", chambre.getId(), 1, "2027-07-15", "2027-07-16").andExpect(status().isCreated());
        assertEquals(2, reservations.count());
    }

    @Test
    void chevauchementPartielRefuseAvecLaDate() throws Exception {
        Chambre chambre = chambre(1, "100.000");
        reserver("k1", chambre.getId(), 1, "2027-07-14", "2027-07-16").andExpect(status().isCreated());
        reserver("k2", chambre.getId(), 1, "2027-07-15", "2027-07-18")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Chambre complète la nuit du 2027-07-15"));
        assertEquals(1, reservations.count());
    }

    @Test
    void reservationsAdjacentesAcceptees() throws Exception {
        Chambre chambre = chambre(1, "100.000");
        reserver("k1", chambre.getId(), 1, "2027-07-13", "2027-07-15").andExpect(status().isCreated());
        reserver("k2", chambre.getId(), 1, "2027-07-15", "2027-07-17").andExpect(status().isCreated());
    }

    @Test
    void reservationEnAttenteExpireeNeBloquePlus() throws Exception {
        Chambre chambre = chambre(1, "100.000");
        reserver("k1", chambre.getId(), 1, "2027-07-14", "2027-07-16").andExpect(status().isCreated());
        horloge.avancer(Duration.ofSeconds(601));
        reserver("k2", chambre.getId(), 1, "2027-07-14", "2027-07-16").andExpect(status().isCreated());
    }

    @Test
    void annulationLiberLesNuits() throws Exception {
        Chambre chambre = chambre(1, "100.000");
        String id = identifiant(reserver("k1", chambre.getId(), 1, "2027-07-14", "2027-07-16"));
        appeler(post("/api/v1/reservations/" + id + "/confirmations")).andExpect(status().isOk());
        reserver("k2", chambre.getId(), 1, "2027-07-14", "2027-07-16").andExpect(status().isConflict());
        appeler(post("/api/v1/reservations/" + id + "/annulations")).andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("ANNULEE"));
        appeler(post("/api/v1/reservations/" + id + "/annulations")).andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("ANNULEE"));
        reserver("k3", chambre.getId(), 1, "2027-07-14", "2027-07-16").andExpect(status().isCreated());
    }

    @Test
    void datesInvalides() throws Exception {
        Chambre chambre = chambre(1, "100.000");
        long id = chambre.getId();
        reserver("a", id, 1, "2027-05-31", "2027-06-03").andExpect(status().isBadRequest());
        reserver("b", id, 1, "2027-07-16", "2027-07-14").andExpect(status().isBadRequest());
        reserver("c", id, 1, "2027-07-14", "2027-07-14").andExpect(status().isBadRequest());
        reserver("d", id, 1, "2027-07-01", "2027-08-01").andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"));
        reserver("e", id, 1, "14/07/2027", "2027-07-16").andExpect(status().isBadRequest());
        reserver("f", id, 1, "2027-07-01", "2027-07-31").andExpect(status().isCreated());
        assertEquals(1, reservations.count());
    }

    @Test
    void memeCleMemeDemandeRejoue() throws Exception {
        Chambre chambre = chambre(2, "100.000");
        String id = identifiant(reserver("k1", chambre.getId(), 1, "2027-07-14", "2027-07-16"));
        reserver("k1", chambre.getId(), 1, "2027-07-14", "2027-07-16")
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        assertEquals(1, reservations.count());
        appeler(get("/api/v1/chambres/" + chambre.getId() + "/disponibilites").param("debut", "2027-07-14").param("fin", "2027-07-15"))
                .andExpect(jsonPath("$[0].reservees").value(1));
    }

    @Test
    void memeCleDemandeDifferenteDonne422() throws Exception {
        Chambre chambre = chambre(2, "100.000");
        reserver("k1", chambre.getId(), 1, "2027-07-14", "2027-07-16").andExpect(status().isCreated());
        reserver("k1", chambre.getId(), 2, "2027-07-14", "2027-07-16")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Clé déjà utilisée avec une autre demande"));
    }

    @Test
    void cleDIdempotenceObligatoire() throws Exception {
        Chambre chambre = chambre(2, "100.000");
        String json = "{\"chambreId\":" + chambre.getId() + ",\"nombre\":1,\"dateDebut\":\"2027-07-14\",\"dateFin\":\"2027-07-16\"}";
        appeler(post("/api/v1/reservations").contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isBadRequest());
        appeler(post("/api/v1/reservations").header("Idempotency-Key", " ").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest());
        appeler(post("/api/v1/reservations").header("Idempotency-Key", "x".repeat(101)).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest());
    }

    @Test
    void confirmationDeuxFois() throws Exception {
        Chambre chambre = chambre(2, "100.000");
        String id = identifiant(reserver("k1", chambre.getId(), 1, "2027-07-14", "2027-07-16"));
        appeler(post("/api/v1/reservations/" + id + "/confirmations")).andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("CONFIRMEE"));
        appeler(post("/api/v1/reservations/" + id + "/confirmations")).andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("CONFIRMEE"));
        appeler(post("/api/v1/reservations/inconnue/confirmations")).andExpect(status().isNotFound());
    }

    @Test
    void expirationAutomatiqueEtConfirmationRefusee() throws Exception {
        Chambre chambre = chambre(1, "100.000");
        String id = identifiant(reserver("k1", chambre.getId(), 1, "2027-07-14", "2027-07-16"));
        horloge.avancer(Duration.ofSeconds(601));
        appeler(post("/api/v1/reservations/" + id + "/confirmations")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Réservation expirée"));
        assertEquals(1, service.expirerLesReservations());
        assertEquals(0, service.expirerLesReservations());
        appeler(get("/api/v1/reservations/" + id)).andExpect(jsonPath("$.statut").value("EXPIREE"));
        appeler(post("/api/v1/reservations/" + id + "/confirmations")).andExpect(status().isConflict());
        appeler(post("/api/v1/reservations/" + id + "/annulations")).andExpect(status().isConflict());
        reserver("k2", chambre.getId(), 1, "2027-07-14", "2027-07-16").andExpect(status().isCreated());
    }

    @Test
    void parametresInvalidesDonnent400ProblemJson() throws Exception {
        Chambre chambre = chambre(2, "100.000");
        String debut = "\"dateDebut\":\"2027-07-14\",\"dateFin\":\"2027-07-16\"}";
        appeler(post("/api/v1/reservations").header("Idempotency-Key", "k1").contentType(MediaType.APPLICATION_JSON)
                .content("{\"chambreId\":" + chambre.getId() + ",\"nombre\":\"deux\"," + debut))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").exists())
                .andExpect(jsonPath("$.detail").exists())
                .andExpect(jsonPath("$.instance").value("/api/v1/reservations"));
        appeler(post("/api/v1/reservations").header("Idempotency-Key", "k2").contentType(MediaType.APPLICATION_JSON)
                .content("{\"chambreId\":" + chambre.getId() + ",\"nombre\":0," + debut)).andExpect(status().isBadRequest());
        appeler(post("/api/v1/reservations").header("Idempotency-Key", "k3").contentType(MediaType.APPLICATION_JSON)
                .content("{\"chambreId\":" + chambre.getId() + ",\"nombre\":11," + debut)).andExpect(status().isBadRequest());
        appeler(post("/api/v1/reservations").header("Idempotency-Key", "k4").contentType(MediaType.APPLICATION_JSON)
                .content("{pas du json")).andExpect(status().isBadRequest());
        appeler(post("/api/v1/reservations").header("Idempotency-Key", "k5").contentType(MediaType.APPLICATION_JSON)
                .content("{\"chambreId\":99999,\"nombre\":1," + debut)).andExpect(status().isNotFound());
    }

    @Test
    void filtreParCleEtParStatut() throws Exception {
        Chambre chambre = chambre(5, "100.000");
        String id = identifiant(reserver("cle-recherchee", chambre.getId(), 1, "2027-07-14", "2027-07-16"));
        reserver("autre", chambre.getId(), 1, "2027-07-14", "2027-07-16").andExpect(status().isCreated());
        appeler(get("/api/v1/reservations").param("cle", "cle-recherchee")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(id));
        appeler(get("/api/v1/reservations").param("statut", "EN_ATTENTE").param("chambreId", String.valueOf(chambre.getId())))
                .andExpect(jsonPath("$.length()").value(2));
        appeler(get("/api/v1/reservations").param("statut", "BIZARRE")).andExpect(status().isBadRequest());
        appeler(get("/api/v1/reservations").param("cle", "inexistante")).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void deuxDemandesSimultaneesPourLaDerniereChambre() throws Exception {
        Chambre chambre = chambre(1, "100.000");
        CountDownLatch depart = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Future<Integer>> futurs = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            String cle = "course-" + i;
            Callable<Integer> tache = () -> {
                depart.await();
                return reserver(cle, chambre.getId(), 1, "2027-07-14", "2027-07-16").andReturn().getResponse().getStatus();
            };
            futurs.add(pool.submit(tache));
        }
        depart.countDown();
        List<Integer> statuts = new ArrayList<>();
        for (Future<Integer> futur : futurs) {
            statuts.add(futur.get());
        }
        pool.shutdown();
        assertTrue(statuts.contains(201), "statuts : " + statuts);
        assertTrue(statuts.contains(409), "statuts : " + statuts);
        assertEquals(1, reservations.count());
    }

    @Test
    void memeCleEnParalleleCreeUneSeuleReservation() throws Exception {
        Chambre chambre = chambre(5, "100.000");
        CountDownLatch depart = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(3);
        List<Future<Integer>> futurs = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            futurs.add(pool.submit(() -> {
                depart.await();
                return reserver("meme-cle", chambre.getId(), 1, "2027-07-14", "2027-07-16").andReturn().getResponse().getStatus();
            }));
        }
        depart.countDown();
        int creations = 0;
        for (Future<Integer> futur : futurs) {
            int code = futur.get();
            assertTrue(code == 201 || code == 200, "statut inattendu : " + code);
            if (code == 201) {
                creations++;
            }
        }
        pool.shutdown();
        assertEquals(1, creations);
        assertEquals(1, reservations.count());
    }

    @Test
    void disponibilitesValidation() throws Exception {
        Chambre chambre = chambre(2, "100.000");
        String base = "/api/v1/chambres/" + chambre.getId() + "/disponibilites";
        appeler(get(base).param("debut", "2027-07-14").param("fin", "2027-08-20")).andExpect(status().isBadRequest());
        appeler(get(base).param("debut", "bidon").param("fin", "2027-08-20")).andExpect(status().isBadRequest());
        appeler(get(base).param("debut", "2027-07-14")).andExpect(status().isBadRequest());
        appeler(get("/api/v1/chambres/9999/disponibilites").param("debut", "2027-07-14").param("fin", "2027-07-15"))
                .andExpect(status().isNotFound());
    }

    @Test
    void modifierLeTotalSousLOccupationFutureDonne409() throws Exception {
        Chambre chambre = chambre(3, "100.000");
        reserver("k1", chambre.getId(), 2, "2027-07-14", "2027-07-16").andExpect(status().isCreated());
        String corps = "{\"type\":\"Double\",\"capacite\":2,\"nombreTotal\":1,\"prix\":100}";
        appeler(put("/api/v1/chambres/" + chambre.getId()).contentType(MediaType.APPLICATION_JSON).content(corps))
                .andExpect(status().isConflict());
        String corpsOk = "{\"type\":\"Suite\",\"capacite\":2,\"nombreTotal\":2,\"prix\":120.5}";
        appeler(put("/api/v1/chambres/" + chambre.getId()).contentType(MediaType.APPLICATION_JSON).content(corpsOk))
                .andExpect(status().isOk()).andExpect(jsonPath("$.type").value("Suite"))
                .andExpect(jsonPath("$.nombreTotal").value(2));
    }

    @Test
    void supprimerUneChambreAvecReservationsDonne409() throws Exception {
        Chambre chambre = chambre(3, "100.000");
        reserver("k1", chambre.getId(), 1, "2027-07-14", "2027-07-16").andExpect(status().isCreated());
        appeler(delete("/api/v1/chambres/" + chambre.getId())).andExpect(status().isConflict());
        Chambre libre = chambre(1, "50.000");
        appeler(delete("/api/v1/chambres/" + libre.getId())).andExpect(status().isNoContent());
        appeler(delete("/api/v1/chambres/" + libre.getId())).andExpect(status().isNotFound());
    }

    @Test
    void crudChambreEtValidation() throws Exception {
        appeler(post("/api/v1/chambres").contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"Double\",\"capacite\":2,\"nombreTotal\":4,\"prix\":99.5}"))
                .andExpect(status().isCreated()).andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.prix").value(99.5));
        String[] invalides = {
            "{\"type\":\"Double\",\"capacite\":2,\"nombreTotal\":4,\"prix\":\"99\"}",
            "{\"type\":\"Double\",\"capacite\":2,\"nombreTotal\":4,\"prix\":10.1234}",
            "{\"type\":\"Double\",\"capacite\":21,\"nombreTotal\":4,\"prix\":10}",
            "{\"type\":\"\",\"capacite\":2,\"nombreTotal\":4,\"prix\":10}",
            "{\"type\":\"Double\",\"capacite\":2,\"nombreTotal\":\"4\",\"prix\":10}"
        };
        for (String corps : invalides) {
            appeler(post("/api/v1/chambres").contentType(MediaType.APPLICATION_JSON).content(corps)).andExpect(status().isBadRequest());
        }
        appeler(get("/api/v1/chambres/99999")).andExpect(status().isNotFound());
        appeler(get("/api/v1/chambres").param("size", "500")).andExpect(status().isBadRequest());
        appeler(get("/api/v1/chambres").param("type", "Double")).andExpect(status().isOk())
                .andExpect(header().string("X-Total-Count", "1"));
    }

    @Test
    void securiteEtTypesDeContenu() throws Exception {
        mvc.perform(get("/api/v1/chambres")).andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "ApiKey"))
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"));
        mvc.perform(get("/api/v1/chambres").header("X-API-Key", "mauvaise")).andExpect(status().isUnauthorized());
        appeler(get("/api/v1/chambres")).andExpect(status().isOk());
        appeler(post("/api/v1/chambres").contentType(MediaType.TEXT_PLAIN).content("abc")).andExpect(status().isUnsupportedMediaType());
        appeler(get("/api/v1/chambres").accept(MediaType.APPLICATION_XML)).andExpect(status().isNotAcceptable());
    }

    @Test
    void identifiantDeCorrelation() throws Exception {
        appeler(get("/api/v1/chambres").header("X-Correlation-ID", "abc-123")).andExpect(header().string("X-Correlation-ID", "abc-123"));
        appeler(get("/api/v1/chambres").header("X-Correlation-ID", "mauvais id!")).andExpect(header().exists("X-Correlation-ID"));
    }
}
