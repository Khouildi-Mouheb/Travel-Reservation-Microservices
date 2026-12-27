package tn.miniprojet.hotel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tn.miniprojet.hotel.repository.ReservationHotelRepository;

@SpringBootTest(properties = {"hotel.simulation.enabled=true", "hotel.expiry.interval-ms=3600000"})
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import(HorlogeDeTest.class)
class SimulationHotelTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ReservationHotelRepository reservations;

    @BeforeEach
    void vider() {
        reservations.deleteAll();
    }

    private static final String CORPS = "{\"chambreId\":999999,\"nombre\":1,\"dateDebut\":\"2027-07-14\",\"dateFin\":\"2027-07-16\"}";

    @Test
    void panne503AvecRetryAfterSansToucherLaBase() throws Exception {
        mvc.perform(post("/api/v1/reservations").header("X-API-Key", "dev-key-change-me")
                        .header("Idempotency-Key", "sim-1").header("X-Simulate-Status", "503")
                        .contentType(MediaType.APPLICATION_JSON).content(CORPS))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "2"))
                .andExpect(header().string("Content-Type", "application/problem+json;charset=UTF-8"));
        assertEquals(0, reservations.count());
    }

    @Test
    void statutNonPermisDonne400() throws Exception {
        mvc.perform(post("/api/v1/reservations").header("X-API-Key", "dev-key-change-me")
                        .header("Idempotency-Key", "sim-2").header("X-Simulate-Status", "418")
                        .contentType(MediaType.APPLICATION_JSON).content(CORPS))
                .andExpect(status().isBadRequest());
    }

    @Test
    void lenteurSimulee() throws Exception {
        long debut = System.currentTimeMillis();
        mvc.perform(post("/api/v1/reservations").header("X-API-Key", "dev-key-change-me")
                        .header("Idempotency-Key", "sim-3").header("X-Simulate-Delay-Ms", "300")
                        .contentType(MediaType.APPLICATION_JSON).content(CORPS))
                .andExpect(status().isNotFound());
        assertEquals(true, System.currentTimeMillis() - debut >= 300);
    }
}
