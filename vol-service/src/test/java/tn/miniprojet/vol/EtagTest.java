package tn.miniprojet.vol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class EtagTest {

    @Autowired
    MockMvc mvc;

    private ResultActions appeler(MockHttpServletRequestBuilder requete) throws Exception {
        return mvc.perform(requete.header("X-API-Key", "dev-key-change-me").contentType(MediaType.APPLICATION_JSON));
    }

    private String reserver() throws Exception {
        String parent = appeler(post("/api/v1/vols").content("{\"numeroVol\":\"TU1\",\"depart\":\"Tunis\",\"arrivee\":\"Paris\",\"dateDepart\":\"2027-07-14T08:30:00Z\",\"nombreTotal\":10,\"prix\":250.5}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Object id = JsonPath.read(parent, "$.id");
        String reservation = appeler(post("/api/v1/reservations").header("Idempotency-Key", "etag-" + System.nanoTime())
                .content("{\"volId\":" + id + ",\"nombre\":1}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return "/api/v1/reservations/" + JsonPath.read(reservation, "$.id");
    }

    private String etag(String url) throws Exception {
        return appeler(get(url)).andExpect(status().isOk()).andReturn().getResponse().getHeader("ETag");
    }

    private int agir(String url, String action, String etag) throws Exception {
        return appeler(post(url + action).header("If-Match", etag)).andReturn().getResponse().getStatus();
    }

    @Test
    void lectureAvecEtagPuis304() throws Exception {
        String url = reserver();
        String etag = etag(url);
        assertEquals("\"" + url.substring(url.lastIndexOf('/') + 1) + "-1\"", etag);
        appeler(get(url).header("If-None-Match", etag)).andExpect(status().isNotModified())
                .andExpect(header().string("ETag", etag)).andExpect(content().string(""));
        appeler(get(url).header("If-None-Match", "\"autre\"")).andExpect(status().isOk());
    }

    @Test
    void modificationConditionnelle() throws Exception {
        String url = reserver();
        String ancien = etag(url);
        String nouveau = appeler(post(url + "/confirmations").header("If-Match", ancien)).andExpect(status().isOk())
                .andReturn().getResponse().getHeader("ETag");
        assertEquals(ancien.replace("-1\"", "-2\""), nouveau);
        appeler(post(url + "/annulations").header("If-Match", ancien)).andExpect(status().isPreconditionFailed())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.detail").value("La ressource a été modifiée"));
        appeler(get(url)).andExpect(jsonPath("$.statut").value("CONFIRMEE"));
        assertEquals(412, agir(url, "/annulations", "nimporte-quoi"));
        assertEquals(200, agir(url, "/annulations", nouveau));
    }

    @Test
    void leRejeuNeChangePasLaVersion() throws Exception {
        String url = reserver();
        appeler(post(url + "/confirmations")).andExpect(status().isOk());
        String etag = etag(url);
        appeler(post(url + "/confirmations")).andExpect(status().isOk()).andExpect(header().string("ETag", etag));
        assertEquals(200, agir(url, "/confirmations", etag));
        assertEquals(etag, etag(url));
    }

    @Test
    void deuxModificationsSimultaneesUneSeuleReussit() throws Exception {
        for (int i = 0; i < 5; i++) {
            String url = reserver();
            String etag = etag(url);
            assertEquals(List.of(200, 412),
                    enMemeTemps(() -> agir(url, "/confirmations", etag), () -> agir(url, "/annulations", etag)));
        }
    }

    private List<Integer> enMemeTemps(Callable<Integer> a, Callable<Integer> b) throws Exception {
        try (var executeur = Executors.newFixedThreadPool(2)) {
            CountDownLatch depart = new CountDownLatch(1);
            var premier = executeur.submit(() -> { depart.await(); return a.call(); });
            var second = executeur.submit(() -> { depart.await(); return b.call(); });
            depart.countDown();
            return Stream.of(premier.get(), second.get()).sorted().toList();
        }
    }
}
