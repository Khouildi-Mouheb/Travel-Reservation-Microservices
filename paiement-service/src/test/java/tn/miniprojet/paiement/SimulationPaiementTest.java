package tn.miniprojet.paiement;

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
import tn.miniprojet.paiement.repository.TransactionRepository;

@SpringBootTest(properties = "paiement.simulation.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import(HorlogeDeTest.class)
class SimulationPaiementTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TransactionRepository transactions;

    @BeforeEach
    void vider() {
        transactions.deleteAll();
    }

    @Test
    void panne503SurUnDebitSansToucherLaBase() throws Exception {
        mvc.perform(post("/api/v1/comptes/C-001/debits").header("X-API-Key", "dev-key-change-me")
                        .header("Idempotency-Key", "sim-1").header("X-Simulate-Status", "503")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"montant\":10}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "2"));
        assertEquals(0, transactions.count());
    }

    @Test
    void lenteurSimuleeSurUneAnnulation() throws Exception {
        long debut = System.currentTimeMillis();
        mvc.perform(post("/api/v1/transactions/inconnue/annulations").header("X-API-Key", "dev-key-change-me")
                        .header("X-Simulate-Delay-Ms", "300"))
                .andExpect(status().isNotFound());
        assertEquals(true, System.currentTimeMillis() - debut >= 300);
    }

    @Test
    void simulationIgnoreeSurLesAutresRoutes() throws Exception {
        mvc.perform(post("/api/v1/comptes").header("X-API-Key", "dev-key-change-me").header("X-Simulate-Status", "503")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"numero\":\"S-1\",\"solde\":1}"))
                .andExpect(status().isCreated());
    }
}
