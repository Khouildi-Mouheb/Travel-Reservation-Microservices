package tn.miniprojet.vol;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import java.time.LocalDateTime;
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
import tn.miniprojet.vol.model.Vol;
import tn.miniprojet.vol.repository.ReservationVolRepository;
import tn.miniprojet.vol.repository.VolRepository;
import tn.miniprojet.vol.service.ReservationService;

@SpringBootTest(properties = "vol.expiry.interval-ms=3600000")
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import(HorlogeDeTest.class)
class ReservationVolTest {

    private static final String CLE_API = "dev-key-change-me";

    @Autowired
    MockMvc mvc;
    @Autowired
    VolRepository vols;
    @Autowired
    ReservationVolRepository reservations;
    @Autowired
    ReservationService service;
    @Autowired
    MutableClock horloge;

    @BeforeEach
    void preparer() {
        horloge.fixer(HorlogeDeTest.DEPART);
        reservations.deleteAll();
        vols.deleteAll();
    }

    private Vol vol(int total, String prix) {
        Vol vol = new Vol();
        vol.setNumeroVol("TU123");
        vol.setDepart("Tunis");
        vol.setArrivee("Paris");
        vol.setDateDepart(LocalDateTime.of(2027, 7, 14, 8, 30));
        vol.setNombreTotal(total);
        vol.setNombreDispo(total);
        vol.setPrix(new BigDecimal(prix));
        return vols.save(vol);
    }

    private ResultActions appeler(MockHttpServletRequestBuilder requete) throws Exception {
        return mvc.perform(requete.header("X-API-Key", CLE_API));
    }

    private ResultActions reserver(String cle, long volId, Object nombre) throws Exception {
        String json = "{\"volId\":" + volId + ",\"nombre\":" + nombre + "}";
        return appeler(post("/api/v1/reservations").header("Idempotency-Key", cle)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private String identifiant(ResultActions resultat) throws Exception {
        return JsonPath.read(resultat.andReturn().getResponse().getContentAsString(), "$.id");
    }

    private int dispo(long volId) {
        return vols.findById(volId).orElseThrow().getNombreDispo();
    }

    @Test
    void reservationReussie() throws Exception {
        Vol vol = vol(5, "150.500");
        reserver("k1", vol.getId(), 2)
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.statut").value("EN_ATTENTE"))
                .andExpect(jsonPath("$.montantTotal").value(301.0))
                .andExpect(jsonPath("$.cleIdempotence").doesNotExist())
                .andExpect(jsonPath("$.empreinte").doesNotExist());
        assertEquals(3, dispo(vol.getId()));
    }

    @Test
    void plusDeStockDonne409EtStockInchange() throws Exception {
        Vol vol = vol(2, "100.000");
        reserver("k1", vol.getId(), 3)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Plus assez de places disponibles"));
        assertEquals(2, dispo(vol.getId()));
        assertEquals(0, reservations.count());
    }

    @Test
    void memeCleMemeDemandeDecrementeUneSeuleFois() throws Exception {
        Vol vol = vol(5, "100.000");
        String id = identifiant(reserver("k1", vol.getId(), 2));
        reserver("k1", vol.getId(), 2).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        assertEquals(1, reservations.count());
        assertEquals(3, dispo(vol.getId()));
    }

    @Test
    void memeCleDemandeDifferenteDonne422EtCleAbsenteDonne400() throws Exception {
        Vol vol = vol(5, "100.000");
        reserver("k1", vol.getId(), 2).andExpect(status().isCreated());
        reserver("k1", vol.getId(), 3).andExpect(status().isUnprocessableContent());
        assertEquals(3, dispo(vol.getId()));
        String json = "{\"volId\":" + vol.getId() + ",\"nombre\":1}";
        appeler(post("/api/v1/reservations").contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isBadRequest());
    }

    @Test
    void confirmationDeuxFois() throws Exception {
        Vol vol = vol(5, "100.000");
        String id = identifiant(reserver("k1", vol.getId(), 1));
        appeler(post("/api/v1/reservations/" + id + "/confirmations")).andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("CONFIRMEE"));
        appeler(post("/api/v1/reservations/" + id + "/confirmations")).andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("CONFIRMEE"));
        appeler(post("/api/v1/reservations/inconnue/confirmations")).andExpect(status().isNotFound());
    }

    @Test
    void annulationRendLeStockUneSeuleFois() throws Exception {
        Vol vol = vol(5, "100.000");
        String id = identifiant(reserver("k1", vol.getId(), 2));
        appeler(post("/api/v1/reservations/" + id + "/confirmations")).andExpect(status().isOk());
        assertEquals(3, dispo(vol.getId()));
        appeler(post("/api/v1/reservations/" + id + "/annulations")).andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("ANNULEE"));
        assertEquals(5, dispo(vol.getId()));
        appeler(post("/api/v1/reservations/" + id + "/annulations")).andExpect(status().isOk());
        assertEquals(5, dispo(vol.getId()));
        appeler(post("/api/v1/reservations/" + id + "/confirmations")).andExpect(status().isConflict());
    }

    @Test
    void expirationRendLeStockUneSeuleFois() throws Exception {
        Vol vol = vol(5, "100.000");
        String id = identifiant(reserver("k1", vol.getId(), 2));
        assertEquals(3, dispo(vol.getId()));
        horloge.avancer(Duration.ofSeconds(601));
        assertEquals(1, service.expirerLesReservations());
        assertEquals(0, service.expirerLesReservations());
        assertEquals(5, dispo(vol.getId()));
        appeler(get("/api/v1/reservations/" + id)).andExpect(jsonPath("$.statut").value("EXPIREE"));
        appeler(post("/api/v1/reservations/" + id + "/annulations")).andExpect(status().isConflict());
        assertEquals(5, dispo(vol.getId()));
    }

    @Test
    void confirmationDUneReservationExpireeDonne409() throws Exception {
        Vol vol = vol(5, "100.000");
        String id = identifiant(reserver("k1", vol.getId(), 1));
        horloge.avancer(Duration.ofSeconds(601));
        appeler(post("/api/v1/reservations/" + id + "/confirmations")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Réservation expirée"));
        service.expirerLesReservations();
        appeler(post("/api/v1/reservations/" + id + "/confirmations")).andExpect(status().isConflict());
    }

    @Test
    void nombreInvalideDonne400ProblemJson() throws Exception {
        Vol vol = vol(5, "100.000");
        reserver("k1", vol.getId(), "\"deux\"").andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").exists())
                .andExpect(jsonPath("$.instance").value("/api/v1/reservations"));
        reserver("k2", vol.getId(), 0).andExpect(status().isBadRequest());
        reserver("k3", vol.getId(), 11).andExpect(status().isBadRequest());
        reserver("k4", vol.getId(), 1.5).andExpect(status().isBadRequest());
        reserver("k5", 99999, 1).andExpect(status().isNotFound());
        assertEquals(5, dispo(vol.getId()));
    }

    @Test
    void filtreParCle() throws Exception {
        Vol vol = vol(9, "100.000");
        String id = identifiant(reserver("cle-recherchee", vol.getId(), 1));
        reserver("autre", vol.getId(), 1).andExpect(status().isCreated());
        appeler(get("/api/v1/reservations").param("cle", "cle-recherchee")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(id));
        appeler(get("/api/v1/reservations").param("volId", String.valueOf(vol.getId())).param("statut", "EN_ATTENTE"))
                .andExpect(jsonPath("$.length()").value(2));
        appeler(get("/api/v1/reservations").param("statut", "BIZARRE")).andExpect(status().isBadRequest());
    }

    @Test
    void crudVolEtValidation() throws Exception {
        String valide = "{\"numeroVol\":\"TU123\",\"depart\":\"Tunis\",\"arrivee\":\"Paris\","
                + "\"dateDepart\":\"2027-07-14T08:30:00Z\",\"nombreTotal\":10,\"prix\":250.5}";
        String corps = appeler(post("/api/v1/vols").contentType(MediaType.APPLICATION_JSON).content(valide))
                .andExpect(status().isCreated()).andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.nombreDispo").value(10))
                .andExpect(jsonPath("$.dateDepart").value("2027-07-14T08:30:00.000Z"))
                .andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(corps, "$.id");
        String[] invalides = {
            "{\"numeroVol\":\"\",\"depart\":\"Tunis\",\"arrivee\":\"Paris\",\"dateDepart\":\"2027-07-14T08:30:00Z\",\"nombreTotal\":10,\"prix\":250}",
            "{\"numeroVol\":\"TU123456789\",\"depart\":\"Tunis\",\"arrivee\":\"Paris\",\"dateDepart\":\"2027-07-14T08:30:00Z\",\"nombreTotal\":10,\"prix\":250}",
            "{\"numeroVol\":\"TU1\",\"depart\":\"Tunis\",\"arrivee\":\"tunis\",\"dateDepart\":\"2027-07-14T08:30:00Z\",\"nombreTotal\":10,\"prix\":250}",
            "{\"numeroVol\":\"TU1\",\"depart\":\"Tunis\",\"arrivee\":\"Paris\",\"dateDepart\":\"demain\",\"nombreTotal\":10,\"prix\":250}",
            "{\"numeroVol\":\"TU1\",\"depart\":\"Tunis\",\"arrivee\":\"Paris\",\"dateDepart\":\"2027-07-14T08:30:00Z\",\"nombreTotal\":10,\"prix\":\"250\"}",
            "{\"numeroVol\":\"TU1\",\"depart\":\"Tunis\",\"arrivee\":\"Paris\",\"dateDepart\":\"2027-07-14T08:30:00Z\",\"nombreTotal\":10,\"prix\":1.2345}"
        };
        for (String invalide : invalides) {
            appeler(post("/api/v1/vols").contentType(MediaType.APPLICATION_JSON).content(invalide)).andExpect(status().isBadRequest());
        }
        appeler(get("/api/v1/vols/" + id)).andExpect(status().isOk());
        appeler(get("/api/v1/vols/99999")).andExpect(status().isNotFound());
        appeler(get("/api/v1/vols").param("depart", "Tunis").param("arrivee", "Paris")).andExpect(jsonPath("$.length()").value(1))
                .andExpect(header().string("X-Total-Count", "1"));
        appeler(get("/api/v1/vols").param("depart", "Rome")).andExpect(jsonPath("$.length()").value(0));
        appeler(get("/api/v1/vols").param("size", "0")).andExpect(status().isBadRequest());
        appeler(delete("/api/v1/vols/" + id)).andExpect(status().isNoContent());
        appeler(delete("/api/v1/vols/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void remplacerAjusteLesPlacesDisponibles() throws Exception {
        Vol vol = vol(5, "100.000");
        reserver("k1", vol.getId(), 3).andExpect(status().isCreated());
        String corps = "{\"numeroVol\":\"TU999\",\"depart\":\"Tunis\",\"arrivee\":\"Rome\","
                + "\"dateDepart\":\"2027-07-15T10:00:00Z\",\"nombreTotal\":8,\"prix\":90}";
        appeler(put("/api/v1/vols/" + vol.getId()).contentType(MediaType.APPLICATION_JSON).content(corps))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nombreTotal").value(8))
                .andExpect(jsonPath("$.nombreDispo").value(5)).andExpect(jsonPath("$.arrivee").value("Rome"));
        String trop = corps.replace("\"nombreTotal\":8", "\"nombreTotal\":2");
        appeler(put("/api/v1/vols/" + vol.getId()).contentType(MediaType.APPLICATION_JSON).content(trop)).andExpect(status().isConflict());
        appeler(put("/api/v1/vols/99999").contentType(MediaType.APPLICATION_JSON).content(corps)).andExpect(status().isNotFound());
        assertEquals(5, dispo(vol.getId()));
    }

    @Test
    void supprimerUnVolAvecReservationsDonne409() throws Exception {
        Vol vol = vol(5, "100.000");
        reserver("k1", vol.getId(), 1).andExpect(status().isCreated());
        appeler(delete("/api/v1/vols/" + vol.getId())).andExpect(status().isConflict());
    }

    @Test
    void securiteEtTypesDeContenu() throws Exception {
        mvc.perform(get("/api/v1/vols")).andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "ApiKey"))
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"));
        mvc.perform(get("/api/v1/vols").header("X-API-Key", "mauvaise")).andExpect(status().isUnauthorized());
        appeler(get("/api/v1/vols")).andExpect(status().isOk());
        appeler(post("/api/v1/vols").contentType(MediaType.TEXT_PLAIN).content("abc")).andExpect(status().isUnsupportedMediaType());
        appeler(get("/api/v1/vols").accept(MediaType.APPLICATION_XML)).andExpect(status().isNotAcceptable());
        appeler(post("/api/v1/vols").contentType(MediaType.APPLICATION_JSON).content("{pas du json")).andExpect(status().isBadRequest());
    }
}
