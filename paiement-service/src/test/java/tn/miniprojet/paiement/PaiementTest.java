package tn.miniprojet.paiement;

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
import java.util.ArrayList;
import java.util.List;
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
import tn.miniprojet.paiement.model.TransactionPaiement;
import tn.miniprojet.paiement.repository.CompteRepository;
import tn.miniprojet.paiement.repository.TransactionRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import(HorlogeDeTest.class)
class PaiementTest {

    private static final String CLE_API = "dev-key-change-me";

    @Autowired
    MockMvc mvc;
    @Autowired
    CompteRepository comptes;
    @Autowired
    TransactionRepository transactions;

    @BeforeEach
    void vider() {
        transactions.deleteAll();
        comptes.deleteAll();
    }

    private ResultActions appeler(MockHttpServletRequestBuilder requete) throws Exception {
        return mvc.perform(requete.header("X-API-Key", CLE_API));
    }

    private void creerCompte(String numero, String solde) throws Exception {
        appeler(post("/api/v1/comptes").contentType(MediaType.APPLICATION_JSON)
                .content("{\"numero\":\"" + numero + "\",\"solde\":" + solde + "}")).andExpect(status().isCreated());
    }

    private ResultActions operer(String type, String numero, String cle, String montantJson) throws Exception {
        return appeler(post("/api/v1/comptes/" + numero + "/" + type).header("Idempotency-Key", cle)
                .contentType(MediaType.APPLICATION_JSON).content("{\"montant\":" + montantJson + "}"));
    }

    private BigDecimal solde(String numero) {
        return comptes.findById(numero).orElseThrow().getSolde();
    }

    private String identifiant(ResultActions resultat) throws Exception {
        return JsonPath.read(resultat.andReturn().getResponse().getContentAsString(), "$.id");
    }

    private void assertSolde(String attendu, String numero) {
        assertEquals(0, new BigDecimal(attendu).compareTo(solde(numero)), "solde obtenu : " + solde(numero));
    }

    @Test
    void debitReussi() throws Exception {
        creerCompte("C-001", "100");
        operer("debits", "C-001", "d1", "30.5")
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.type").value("DEBIT"))
                .andExpect(jsonPath("$.statut").value("REUSSIE"))
                .andExpect(jsonPath("$.montant").value(30.5))
                .andExpect(jsonPath("$.soldeApres").value(69.5))
                .andExpect(jsonPath("$.cleIdempotence").doesNotExist());
        assertSolde("69.5", "C-001");
    }

    @Test
    void soldeInsuffisantEnregistreUneTransactionRefusee() throws Exception {
        creerCompte("C-001", "50");
        operer("debits", "C-001", "d1", "80")
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.detail").value("Solde insuffisant"));
        assertSolde("50", "C-001");
        List<TransactionPaiement> liste = transactions.findAll();
        assertEquals(1, liste.size());
        assertEquals("REFUSEE", liste.get(0).getStatut());
        assertEquals(null, liste.get(0).getSoldeApres());
    }

    @Test
    void rejeuDUnDebitNeDebitePasDeuxFois() throws Exception {
        creerCompte("C-001", "100");
        String id = identifiant(operer("debits", "C-001", "d1", "30"));
        operer("debits", "C-001", "d1", "30").andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        assertSolde("70", "C-001");
        assertEquals(1, transactions.count());
    }

    @Test
    void rejeuDUnDebitRefuseDonneEncore409() throws Exception {
        creerCompte("C-001", "10");
        operer("debits", "C-001", "d1", "30").andExpect(status().isConflict());
        operer("debits", "C-001", "d1", "30").andExpect(status().isConflict());
        assertEquals(1, transactions.count());
        assertSolde("10", "C-001");
    }

    @Test
    void cleReutiliseeAvecUnAutreMontantDonne422() throws Exception {
        creerCompte("C-001", "100");
        operer("debits", "C-001", "d1", "30").andExpect(status().isCreated());
        operer("debits", "C-001", "d1", "40").andExpect(status().isUnprocessableContent());
        operer("credits", "C-001", "d1", "30").andExpect(status().isUnprocessableContent());
        assertSolde("70", "C-001");
    }

    @Test
    void cleObligatoireEtCompteInconnu() throws Exception {
        creerCompte("C-001", "100");
        appeler(post("/api/v1/comptes/C-001/debits").contentType(MediaType.APPLICATION_JSON).content("{\"montant\":10}"))
                .andExpect(status().isBadRequest());
        operer("debits", "INCONNU", "d1", "10").andExpect(status().isNotFound());
        operer("credits", "INCONNU", "d2", "10").andExpect(status().isNotFound());
        assertEquals(0, transactions.count());
    }

    @Test
    void creditReussi() throws Exception {
        creerCompte("C-001", "100");
        operer("credits", "C-001", "c1", "25.250")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("CREDIT"))
                .andExpect(jsonPath("$.soldeApres").value(125.25));
        assertSolde("125.25", "C-001");
    }

    @Test
    void montantsInvalidesDonnent400() throws Exception {
        creerCompte("C-001", "100");
        String[] invalides = {"0", "-5", "\"10\"", "10.1234", "1000001", "null", "true"};
        int numero = 0;
        for (String montant : invalides) {
            operer("debits", "C-001", "bad-" + numero++, montant).andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith("application/problem+json"));
        }
        appeler(post("/api/v1/comptes/C-001/debits").header("Idempotency-Key", "bad-x")
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
        assertSolde("100", "C-001");
        assertEquals(0, transactions.count());
    }

    @Test
    void annulationDUnDebitRendLeSoldeUneSeuleFois() throws Exception {
        creerCompte("C-001", "100");
        String id = identifiant(operer("debits", "C-001", "d1", "30"));
        appeler(post("/api/v1/transactions/" + id + "/annulations")).andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("ANNULEE"))
                .andExpect(jsonPath("$.soldeApres").value(100));
        assertSolde("100", "C-001");
        appeler(post("/api/v1/transactions/" + id + "/annulations")).andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("ANNULEE"));
        assertSolde("100", "C-001");
        appeler(post("/api/v1/transactions/inconnue/annulations")).andExpect(status().isNotFound());
    }

    @Test
    void annulationDUnCreditImpossibleSiSoldeInsuffisant() throws Exception {
        creerCompte("C-001", "100");
        String credit = identifiant(operer("credits", "C-001", "c1", "50"));
        operer("debits", "C-001", "d1", "140").andExpect(status().isCreated());
        assertSolde("10", "C-001");
        appeler(post("/api/v1/transactions/" + credit + "/annulations")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Solde insuffisant pour annuler ce crédit"));
        assertSolde("10", "C-001");
        appeler(get("/api/v1/transactions/" + credit)).andExpect(jsonPath("$.statut").value("REUSSIE"));
    }

    @Test
    void annulationDUneTransactionRefuseeDonne409() throws Exception {
        creerCompte("C-001", "10");
        operer("debits", "C-001", "d1", "30").andExpect(status().isConflict());
        String id = transactions.findAll().get(0).getId();
        appeler(post("/api/v1/transactions/" + id + "/annulations")).andExpect(status().isConflict());
    }

    @Test
    void dixDebitsSimultanesSurUnSolde() throws Exception {
        creerCompte("C-001", "100");
        CountDownLatch depart = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(10);
        List<Future<Integer>> futurs = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            String cle = "course-" + i;
            futurs.add(pool.submit(() -> {
                depart.await();
                return operer("debits", "C-001", cle, "20").andReturn().getResponse().getStatus();
            }));
        }
        depart.countDown();
        int reussis = 0;
        int refuses = 0;
        for (Future<Integer> futur : futurs) {
            int code = futur.get();
            if (code == 201) {
                reussis++;
            } else if (code == 409) {
                refuses++;
            }
        }
        pool.shutdown();
        assertEquals(5, reussis);
        assertEquals(5, refuses);
        assertEquals(5, transactions.findAll().stream().filter(t -> t.getStatut().equals("REUSSIE")).count());
        assertEquals(5, transactions.findAll().stream().filter(t -> t.getStatut().equals("REFUSEE")).count());
        assertSolde("0", "C-001");
    }

    @Test
    void coherenceDuSoldeAvecLeJournal() throws Exception {
        creerCompte("C-001", "100");
        operer("credits", "C-001", "c1", "40").andExpect(status().isCreated());
        operer("debits", "C-001", "d1", "25").andExpect(status().isCreated());
        operer("debits", "C-001", "d2", "1000").andExpect(status().isConflict());
        appeler(put("/api/v1/comptes/C-001").contentType(MediaType.APPLICATION_JSON).content("{\"solde\":200}")).andExpect(status().isOk());
        operer("debits", "C-001", "d3", "60").andExpect(status().isCreated());
        BigDecimal attendu = new BigDecimal("100");
        for (TransactionPaiement t : transactions.findAll()) {
            if (!t.getStatut().equals("REUSSIE")) {
                continue;
            }
            if (t.getType().equals("DEBIT")) {
                attendu = attendu.subtract(t.getMontant());
            } else {
                attendu = attendu.add(t.getMontant());
            }
        }
        assertEquals(0, attendu.compareTo(solde("C-001")), "solde attendu : " + attendu);
        assertSolde("140", "C-001");
    }

    @Test
    void putAjusteLeSoldeEtJournaliseUnAjustement() throws Exception {
        creerCompte("C-001", "100");
        appeler(put("/api/v1/comptes/C-001").contentType(MediaType.APPLICATION_JSON).content("{\"solde\":60.5}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.solde").value(60.5));
        List<TransactionPaiement> liste = transactions.findAll();
        assertEquals(1, liste.size());
        assertEquals("AJUSTEMENT", liste.get(0).getType());
        assertEquals(0, new BigDecimal("-39.5").compareTo(liste.get(0).getMontant()));
        assertEquals(0, new BigDecimal("60.5").compareTo(liste.get(0).getSoldeApres()));
        assertEquals("REUSSIE", liste.get(0).getStatut());
    }

    @Test
    void putAvecLeMemeSoldeNeCreeRien() throws Exception {
        creerCompte("C-001", "100");
        appeler(put("/api/v1/comptes/C-001").contentType(MediaType.APPLICATION_JSON).content("{\"solde\":100.000}"))
                .andExpect(status().isOk());
        assertEquals(0, transactions.count());
    }

    @Test
    void putInvalide() throws Exception {
        creerCompte("C-001", "100");
        appeler(put("/api/v1/comptes/C-001").contentType(MediaType.APPLICATION_JSON).content("{\"solde\":-1}")).andExpect(status().isBadRequest());
        appeler(put("/api/v1/comptes/C-001").contentType(MediaType.APPLICATION_JSON).content("{\"solde\":\"5\"}")).andExpect(status().isBadRequest());
        appeler(put("/api/v1/comptes/C-001").contentType(MediaType.APPLICATION_JSON).content("{\"solde\":1.2345}")).andExpect(status().isBadRequest());
        appeler(put("/api/v1/comptes/INCONNU").contentType(MediaType.APPLICATION_JSON).content("{\"solde\":5}")).andExpect(status().isNotFound());
        assertSolde("100", "C-001");
    }

    @Test
    void annulationDUnAjustementDonne409() throws Exception {
        creerCompte("C-001", "100");
        appeler(put("/api/v1/comptes/C-001").contentType(MediaType.APPLICATION_JSON).content("{\"solde\":60}")).andExpect(status().isOk());
        String id = transactions.findAll().get(0).getId();
        appeler(post("/api/v1/transactions/" + id + "/annulations")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Un ajustement ne s'annule pas : fais un nouveau PUT"));
        assertSolde("60", "C-001");
    }

    @Test
    void suppressionDUnCompte() throws Exception {
        creerCompte("C-001", "100");
        creerCompte("C-002", "0");
        operer("debits", "C-001", "d1", "10").andExpect(status().isCreated());
        appeler(delete("/api/v1/comptes/C-001")).andExpect(status().isConflict());
        appeler(delete("/api/v1/comptes/C-002")).andExpect(status().isNoContent());
        appeler(delete("/api/v1/comptes/C-002")).andExpect(status().isNotFound());
    }

    @Test
    void creationEtLectureDesComptes() throws Exception {
        appeler(post("/api/v1/comptes").contentType(MediaType.APPLICATION_JSON).content("{\"numero\":\"C-001\",\"solde\":12.5}"))
                .andExpect(status().isCreated()).andExpect(header().string("Location", "/api/v1/comptes/C-001"))
                .andExpect(jsonPath("$.solde").value(12.5));
        appeler(post("/api/v1/comptes").contentType(MediaType.APPLICATION_JSON).content("{\"numero\":\"C-001\",\"solde\":1}"))
                .andExpect(status().isConflict());
        String[] invalides = {
            "{\"numero\":\"\",\"solde\":1}",
            "{\"numero\":\"A B\",\"solde\":1}",
            "{\"numero\":\"123456789012345678901\",\"solde\":1}",
            "{\"numero\":\"C-2\",\"solde\":-1}",
            "{\"numero\":\"C-2\",\"solde\":\"1\"}",
            "{\"numero\":12,\"solde\":1}"
        };
        for (String corps : invalides) {
            appeler(post("/api/v1/comptes").contentType(MediaType.APPLICATION_JSON).content(corps)).andExpect(status().isBadRequest());
        }
        appeler(get("/api/v1/comptes/C-001")).andExpect(status().isOk());
        appeler(get("/api/v1/comptes/INCONNU")).andExpect(status().isNotFound());
        appeler(get("/api/v1/comptes")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(header().string("X-Total-Count", "1"));
        appeler(get("/api/v1/comptes").param("size", "101")).andExpect(status().isBadRequest());
    }

    @Test
    void filtresDesTransactions() throws Exception {
        creerCompte("C-001", "100");
        String id = identifiant(operer("debits", "C-001", "cle-recherchee", "10"));
        operer("credits", "C-001", "autre", "10").andExpect(status().isCreated());
        appeler(get("/api/v1/transactions").param("cle", "cle-recherchee")).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id));
        appeler(get("/api/v1/transactions").param("type", "CREDIT")).andExpect(jsonPath("$.length()").value(1));
        appeler(get("/api/v1/transactions").param("compteNumero", "C-001").param("statut", "REUSSIE"))
                .andExpect(jsonPath("$.length()").value(2));
        appeler(get("/api/v1/transactions").param("type", "BIZARRE")).andExpect(status().isBadRequest());
        appeler(get("/api/v1/transactions/inconnue")).andExpect(status().isNotFound());
    }

    @Test
    void securiteEtTypesDeContenu() throws Exception {
        mvc.perform(get("/api/v1/comptes")).andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "ApiKey"))
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"));
        mvc.perform(get("/api/v1/comptes").header("X-API-Key", "mauvaise")).andExpect(status().isUnauthorized());
        appeler(post("/api/v1/comptes").contentType(MediaType.TEXT_PLAIN).content("abc")).andExpect(status().isUnsupportedMediaType());
        appeler(get("/api/v1/comptes").accept(MediaType.APPLICATION_XML)).andExpect(status().isNotAcceptable());
        appeler(post("/api/v1/comptes").contentType(MediaType.APPLICATION_JSON).content("{pas du json")).andExpect(status().isBadRequest());
    }
}
