package tn.miniprojet.paiement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

    private String compte() throws Exception {
        String numero = "E-" + System.nanoTime();
        appeler(post("/api/v1/comptes").content("{\"numero\":\"" + numero + "\",\"solde\":100}")).andExpect(status().isCreated())
                .andExpect(header().string("ETag", "\"" + numero + "-1\""));
        return "/api/v1/comptes/" + numero;
    }

    private String etag(String url) throws Exception {
        return appeler(get(url)).andReturn().getResponse().getHeader("ETag");
    }

    private ResultActions remplacer(String url, int solde, String etag) throws Exception {
        return appeler(put(url).header("If-Match", etag).content("{\"solde\":" + solde + "}"));
    }

    private ResultActions debiter(String url, String montant, String cle) throws Exception {
        return appeler(post(url + "/debits").header("Idempotency-Key", cle).content("{\"montant\":" + montant + "}"));
    }

    @Test
    void lectureAvecEtagPuis304() throws Exception {
        String url = compte();
        appeler(get(url).header("If-None-Match", etag(url))).andExpect(status().isNotModified()).andExpect(content().string(""));
        appeler(get(url).header("If-None-Match", "\"autre\"")).andExpect(status().isOk());
    }

    @Test
    void modificationConditionnelle() throws Exception {
        String url = compte();
        String ancien = etag(url);
        remplacer(url, 200, ancien).andExpect(status().isOk()).andExpect(header().string("ETag", ancien.replace("-1\"", "-2\"")));
        remplacer(url, 300, ancien).andExpect(status().isPreconditionFailed())
                .andExpect(jsonPath("$.detail").value("La ressource a été modifiée"));
        appeler(get(url)).andExpect(jsonPath("$.solde").value(200.0));
        appeler(put(url).content("{\"solde\":300}")).andExpect(status().isOk());
    }

    @Test
    void unDebitChangeLaVersionMaisPasSonRejeu() throws Exception {
        String url = compte();
        String ancien = etag(url);
        String cle = "etag-" + System.nanoTime();
        debiter(url, "10", cle).andExpect(status().isCreated());
        String apres = etag(url);
        assertEquals(ancien.replace("-1\"", "-2\""), apres);
        debiter(url, "10.000", cle).andExpect(status().isOk());
        debiter(url, "11", cle).andExpect(status().isUnprocessableContent());
        assertEquals(apres, etag(url));
        remplacer(url, 500, ancien).andExpect(status().isPreconditionFailed());
    }

    @Test
    void deuxModificationsSimultaneesUneSeuleReussit() throws Exception {
        for (int i = 0; i < 5; i++) {
            String url = compte();
            String etag = etag(url);
            assertEquals(List.of(200, 412), enMemeTemps(
                    () -> remplacer(url, 200, etag).andReturn().getResponse().getStatus(),
                    () -> remplacer(url, 300, etag).andReturn().getResponse().getStatus()));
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
