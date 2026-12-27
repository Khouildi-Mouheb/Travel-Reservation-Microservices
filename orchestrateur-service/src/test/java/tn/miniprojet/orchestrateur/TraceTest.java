package tn.miniprojet.orchestrateur;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tn.miniprojet.orchestrateur.security.Jetons;

/** Un vrai serveur HTTP joue les trois services et retient les en-têtes reçus. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class TraceTest {

    record Appel(String service, String traceparent, String correlation) {
    }

    private static final List<Appel> APPELS = new CopyOnWriteArrayList<>();
    private static HttpServer serveur;

    @Autowired
    MockMvc mvc;
    @Autowired
    Jetons jetons;

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry proprietes) throws Exception {
        serveur = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        serveur.createContext("/", echange -> {
            var entetes = echange.getRequestHeaders();
            APPELS.add(new Appel(echange.getRequestURI().getPath().split("/")[1], entetes.getFirst("traceparent"),
                    entetes.getFirst("X-Correlation-ID")));
            byte[] corps = "{\"id\":\"x\",\"montantTotal\":100,\"dateDepart\":\"2027-07-14T08:30:00.000Z\"}".getBytes();
            echange.getResponseHeaders().add("Content-Type", "application/json");
            echange.sendResponseHeaders(200, corps.length);
            echange.getResponseBody().write(corps);
            echange.close();
        });
        serveur.start();
        for (String service : List.of("vol", "hotel", "paiement")) {
            proprietes.add("services." + service, () -> "http://localhost:" + serveur.getAddress().getPort() + "/" + service);
        }
    }

    @AfterAll
    static void arreter() {
        serveur.stop(0);
    }

    @BeforeEach
    void vider() {
        APPELS.clear();
    }

    @Test
    void laTraceRecueEstTransmiseAuxTroisServices(CapturedOutput sortie) throws Exception {
        String trace = "4bf92f3577b34da6a3ce929d0e0e4736";
        reserver("trace-1", "00-" + trace + "-00f067aa0ba902b7-01");
        assertEquals(Set.of("vol", "hotel", "paiement"), APPELS.stream().map(Appel::service).collect(Collectors.toSet()));
        assertTrue(APPELS.stream().allMatch(a -> a.traceparent().matches("00-" + trace + "-[0-9a-f]{16}-01")), APPELS.toString());
        assertEquals(APPELS.size(), APPELS.stream().map(Appel::traceparent).distinct().count());
        assertTrue(APPELS.stream().allMatch(a -> a.correlation().equals("corr-trace-1")));
        assertTrue(sortie.getOut().lines().anyMatch(l -> l.contains("corr-trace-1") && l.contains(trace) && l.contains("CONFIRME")));
    }

    @Test
    void uneTraceEstCreeeSiLeClientNEnEnvoiePas() throws Exception {
        reserver("trace-2", null);
        assertEquals(1, APPELS.stream().map(a -> a.traceparent().substring(3, 35)).distinct().count());
    }

    private void reserver(String cle, String traceparent) throws Exception {
        var requete = post("/api/v1/sejours")
                .header("Authorization", "Bearer " + jetons.creer("client-demo", "Demo-Client-1").orElseThrow())
                .header("Idempotency-Key", cle).header("X-Correlation-ID", "corr-" + cle)
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14",
                         "dateFin":"2027-07-16","compteNumero":"C-1"}""");
        if (traceparent != null) {
            requete.header("traceparent", traceparent);
        }
        mvc.perform(requete).andExpect(status().isCreated()).andExpect(header().string("X-Correlation-ID", "corr-" + cle));
    }
}
