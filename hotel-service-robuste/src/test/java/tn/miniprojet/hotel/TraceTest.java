package tn.miniprojet.hotel;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@ExtendWith(OutputCaptureExtension.class)
class TraceTest {

    @Autowired
    MockMvc mvc;

    @Test
    void lIdentifiantDeTraceRecuEstDansLesJournaux(CapturedOutput sortie) throws Exception {
        String trace = "4bf92f3577b34da6a3ce929d0e0e4736";
        mvc.perform(post("/api/v1/chambres").header("X-API-Key", "dev-key-change-me")
                        .header("traceparent", "00-" + trace + "-00f067aa0ba902b7-01").header("X-Correlation-ID", "corr-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"Double\",\"capacite\":2,\"nombreTotal\":4,\"prix\":100}"))
                .andExpect(status().isCreated()).andExpect(header().string("X-Correlation-ID", "corr-1"));
        assertTrue(sortie.getOut().lines().anyMatch(ligne -> ligne.contains("Chambre ") && ligne.contains(trace)
                && ligne.contains("[corr-1]")));
    }
}
