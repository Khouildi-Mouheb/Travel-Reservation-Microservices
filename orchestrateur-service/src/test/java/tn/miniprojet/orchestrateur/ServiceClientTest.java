package tn.miniprojet.orchestrateur;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import tn.miniprojet.orchestrateur.client.ServiceClient;
import tn.miniprojet.orchestrateur.client.ServiceDistant;

/** Vrai serveur HTTP local : on programme les statuts renvoyés, le dernier se répète. */
class ServiceClientTest {

    private HttpServer serveur;
    private ServiceClient client;
    private final List<Integer> statuts = new ArrayList<>();
    private final List<String> cles = new ArrayList<>();

    @BeforeEach
    void demarrer() throws Exception {
        serveur = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        serveur.createContext("/", echange -> {
            cles.add(echange.getRequestHeaders().getFirst("X-API-Key") + "/"
                    + echange.getRequestHeaders().getFirst("Idempotency-Key"));
            byte[] corps = "{\"detail\":\"test\"}".getBytes();
            echange.getResponseHeaders().add("Content-Type", "application/json");
            echange.sendResponseHeaders(statuts.size() > 1 ? statuts.remove(0) : statuts.get(0), corps.length);
            echange.getResponseBody().write(corps);
            echange.close();
        });
        serveur.start();
        String url = "http://localhost:" + serveur.getAddress().getPort();
        client = new ServiceClient(RestClient.builder(), url, url, "http://localhost:1", "cle-api");
    }

    @AfterEach
    void arreter() {
        serveur.stop(0);
    }

    @Test
    void reessaieApresUnePanneAvecLaMemeCle() {
        statuts.addAll(List.of(503, 503, 201));
        var r = client.post(ServiceDistant.VOL, "/reservations", null, "k1");
        assertTrue(r.ok());
        assertEquals(3, r.tentatives());
        assertEquals(List.of("cle-api/k1", "cle-api/k1", "cle-api/k1"), cles);
    }

    @Test
    void neReessaiePasUnRefusMetier() {
        statuts.add(409);
        var r = client.post(ServiceDistant.VOL, "/reservations", null, "k1");
        assertTrue(r.refus());
        assertEquals("test", r.detail());
        assertEquals(1, cles.size());
    }

    @Test
    void uneCleDApiRefuseeNEstPasUnRefusMetier() {
        statuts.add(401);
        var r = client.get(ServiceDistant.VOL, "/vols/1");
        assertFalse(r.ok() || r.refus());
    }

    @Test
    void leDisjoncteurBloqueApresCinqEchecsSansToucherLesAutresServices() {
        statuts.add(503);
        client.get(ServiceDistant.VOL, "/vols/1");
        client.get(ServiceDistant.VOL, "/vols/1");
        assertEquals(5, cles.size());
        assertTrue(client.disjoncteurOuvert(ServiceDistant.VOL));
        assertEquals(0, client.get(ServiceDistant.VOL, "/vols/1").tentatives());
        assertEquals(5, cles.size());
        assertFalse(client.disjoncteurOuvert(ServiceDistant.HOTEL));
    }

    @Test
    void unServiceEteintDonneLeStatutZero() {
        var r = client.get(ServiceDistant.PAIEMENT, "/");
        assertEquals(0, r.statut());
        assertFalse(client.joignable(ServiceDistant.PAIEMENT));
    }
}
