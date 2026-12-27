package tn.miniprojet.hotel;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tn.miniprojet.hotel.repository.ChambreRepository;
import tn.miniprojet.hotel.repository.ReservationHotelRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class HotelSimpleTest {

    private static final String CLE = "dev-key-change-me";
    private static final String DEBUT = LocalDate.now().plusDays(30).toString();
    private static final String FIN = LocalDate.now().plusDays(32).toString();

    @Autowired
    MockMvc mvc;
    @Autowired
    ChambreRepository chambres;
    @Autowired
    ReservationHotelRepository reservations;

    @BeforeEach
    void vider() {
        reservations.deleteAll();
        chambres.deleteAll();
    }

    private ResultActions envoyer(MockHttpServletRequestBuilder requete, String json, String... entetes) throws Exception {
        requete.header("X-API-Key", CLE).contentType(MediaType.APPLICATION_JSON).content(json);
        for (int i = 0; i < entetes.length; i += 2) {
            requete.header(entetes[i], entetes[i + 1]);
        }
        return mvc.perform(requete);
    }

    private ResultActions appeler(MockHttpServletRequestBuilder requete) throws Exception {
        return mvc.perform(requete.header("X-API-Key", CLE));
    }

    private long creerChambre(int total, String prix) throws Exception {
        String json = "{\"type\":\"Double\",\"capacite\":2,\"nombreTotal\":" + total + ",\"prix\":" + prix + "}";
        String corps = envoyer(post("/api/v1/chambres"), json).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return Long.parseLong(corps.replaceAll(".*\"id\":(\\d+).*", "$1"));
    }

    private String corpsReservation(long chambre, int nombre) {
        return "{\"chambreId\":" + chambre + ",\"nombre\":" + nombre + ",\"dateDebut\":\"" + DEBUT + "\",\"dateFin\":\"" + FIN + "\"}";
    }

    private String reserver(long chambre, int nombre, String cle) throws Exception {
        String corps = envoyer(post("/api/v1/reservations"), corpsReservation(chambre, nombre), "Idempotency-Key", cle)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return corps.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");
    }

    @Test
    void creerChambreInitialiseLeCompteur() throws Exception {
        envoyer(post("/api/v1/chambres"), "{\"type\":\"Double\",\"capacite\":2,\"nombreTotal\":5,\"prix\":100}")
                .andExpect(status().isCreated()).andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.nombreDispo").value(5)).andExpect(jsonPath("$.nombreTotal").value(5));
    }

    @Test
    void validationDeLaChambre() throws Exception {
        envoyer(post("/api/v1/chambres"), "{\"type\":\"\",\"capacite\":2,\"nombreTotal\":5,\"prix\":100}").andExpect(status().isBadRequest());
        envoyer(post("/api/v1/chambres"), "{\"type\":\"D\",\"capacite\":\"2\",\"nombreTotal\":5,\"prix\":100}").andExpect(status().isBadRequest());
        envoyer(post("/api/v1/chambres"), "{\"type\":\"D\",\"capacite\":2,\"nombreTotal\":5,\"prix\":-1}").andExpect(status().isBadRequest());
    }

    @Test
    void reservationReussieCalculeLeMontantEtDecrementeLeCompteur() throws Exception {
        long chambre = creerChambre(3, "100.500");
        envoyer(post("/api/v1/reservations"), corpsReservation(chambre, 2), "Idempotency-Key", "a-1")
                .andExpect(status().isCreated()).andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.statut").value("EN_ATTENTE")).andExpect(jsonPath("$.nuits").value(2))
                .andExpect(jsonPath("$.montantTotal").value(402.0)).andExpect(jsonPath("$.expireA").doesNotExist());
        appeler(get("/api/v1/chambres/" + chambre)).andExpect(jsonPath("$.nombreDispo").value(1));
    }

    @Test
    void plusDeChambresDonne409() throws Exception {
        long chambre = creerChambre(1, "50");
        reserver(chambre, 1, "b-1");
        envoyer(post("/api/v1/reservations"), corpsReservation(chambre, 1), "Idempotency-Key", "b-2").andExpect(status().isConflict());
        appeler(get("/api/v1/chambres/" + chambre)).andExpect(jsonPath("$.nombreDispo").value(0));
    }

    @Test
    void rejouerLaMemeCleCreeUneDeuxiemeReservation() throws Exception {
        long chambre = creerChambre(5, "50");
        reserver(chambre, 1, "meme-cle");
        reserver(chambre, 1, "meme-cle");
        appeler(get("/api/v1/reservations?chambreId=" + chambre)).andExpect(jsonPath("$", hasSize(2)));
        appeler(get("/api/v1/chambres/" + chambre)).andExpect(jsonPath("$.nombreDispo").value(3));
    }

    @Test
    void confirmationEtAnnulationSontRejouables() throws Exception {
        long chambre = creerChambre(2, "50");
        String id = reserver(chambre, 1, "c-1");
        appeler(post("/api/v1/reservations/" + id + "/confirmations")).andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("CONFIRMEE"));
        appeler(post("/api/v1/reservations/" + id + "/confirmations")).andExpect(status().isOk());
        appeler(post("/api/v1/reservations/" + id + "/annulations")).andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("ANNULEE"));
        appeler(post("/api/v1/reservations/" + id + "/annulations")).andExpect(status().isOk());
        appeler(get("/api/v1/chambres/" + chambre)).andExpect(jsonPath("$.nombreDispo").value(2));
        appeler(post("/api/v1/reservations/" + id + "/confirmations")).andExpect(status().isConflict());
    }

    @Test
    void datesInvalidesEtChambreInconnue() throws Exception {
        long chambre = creerChambre(2, "50");
        envoyer(post("/api/v1/reservations"), "{\"chambreId\":" + chambre + ",\"nombre\":1,\"dateDebut\":\"2020-01-01\",\"dateFin\":\"2020-01-03\"}")
                .andExpect(status().isBadRequest());
        envoyer(post("/api/v1/reservations"), "{\"chambreId\":" + chambre + ",\"nombre\":1,\"dateDebut\":\"" + FIN + "\",\"dateFin\":\"" + DEBUT + "\"}")
                .andExpect(status().isBadRequest());
        envoyer(post("/api/v1/reservations"), corpsReservation(999999, 1)).andExpect(status().isNotFound());
        appeler(get("/api/v1/reservations/inconnue")).andExpect(status().isNotFound());
    }

    @Test
    void remplacerEtSupprimer() throws Exception {
        long chambre = creerChambre(3, "50");
        reserver(chambre, 2, "d-1");
        envoyer(put("/api/v1/chambres/" + chambre), "{\"type\":\"Suite\",\"capacite\":3,\"nombreTotal\":1,\"prix\":80}").andExpect(status().isConflict());
        envoyer(put("/api/v1/chambres/" + chambre), "{\"type\":\"Suite\",\"capacite\":3,\"nombreTotal\":6,\"prix\":80}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.nombreDispo").value(4));
        appeler(delete("/api/v1/chambres/" + chambre)).andExpect(status().isConflict());
        appeler(delete("/api/v1/chambres/999999")).andExpect(status().isNotFound());
    }

    @Test
    void securiteEtTypesDeContenu() throws Exception {
        mvc.perform(get("/api/v1/chambres")).andExpect(status().isUnauthorized()).andExpect(header().string("WWW-Authenticate", "ApiKey"));
        mvc.perform(post("/api/v1/chambres").header("X-API-Key", CLE).contentType(MediaType.TEXT_PLAIN).content("x")).andExpect(status().isUnsupportedMediaType());
        mvc.perform(get("/api/v1/chambres").header("X-API-Key", CLE).accept(MediaType.APPLICATION_XML)).andExpect(status().isNotAcceptable());
    }
}
