package tn.miniprojet.paiement;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class ValidationTest {

    @Autowired
    MockMvc mvc;

    @ParameterizedTest(name = "{0} : {2} = {3}")
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
            /api/v1/comptes | {"numero":"C-1","solde":10} | numero | ""
            /api/v1/comptes | {"numero":"C-1","solde":10} | numero | "   "
            /api/v1/comptes | {"numero":"C-1","solde":10} | numero | "xxxxxxxxxxxxxxxxxxxxx"
            /api/v1/comptes | {"numero":"C-1","solde":10} | numero | 12
            /api/v1/comptes | {"numero":"C-1","solde":10} | numero | ABSENT
            /api/v1/comptes | {"numero":"C-1","solde":10} | numero | "a/b"
            /api/v1/comptes | {"numero":"C-1","solde":10} | solde | -1
            /api/v1/comptes | {"numero":"C-1","solde":10} | solde | 1000000001
            /api/v1/comptes | {"numero":"C-1","solde":10} | solde | 1.2345
            /api/v1/comptes | {"numero":"C-1","solde":10} | solde | "10"
            /api/v1/comptes | {"numero":"C-1","solde":10} | solde | ABSENT
            /api/v1/comptes/C-1/debits | {"montant":10} | montant | 0
            /api/v1/comptes/C-1/debits | {"montant":10} | montant | -1
            /api/v1/comptes/C-1/debits | {"montant":10} | montant | 1000001
            /api/v1/comptes/C-1/debits | {"montant":10} | montant | 1.2345
            /api/v1/comptes/C-1/debits | {"montant":10} | montant | "10"
            /api/v1/comptes/C-1/debits | {"montant":10} | montant | ABSENT
            /api/v1/comptes/C-1/credits | {"montant":10} | montant | 0
            /api/v1/comptes/C-1/credits | {"montant":10} | montant | ABSENT
            """)
    void champInvalide(String chemin, String valide, String champ, String valeur) throws Exception {
        String corps = "ABSENT".equals(valeur)
                ? valide.replaceAll("\"" + champ + "\":(\"[^\"]*\"|[^,}]+),?", "").replace(",}", "}")
                : valide.replaceAll("\"" + champ + "\":(\"[^\"]*\"|[^,}]+)", "\"" + champ + "\":" + valeur);
        mvc.perform(post(chemin).header("X-API-Key", "dev-key-change-me").header("Idempotency-Key", "validation")
                        .contentType(MediaType.APPLICATION_JSON).content(corps))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.errors[*].field").value(hasItem(champ)))
                .andExpect(jsonPath("$.errors[0].message").isNotEmpty())
                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    @ParameterizedTest
    @CsvSource({"/api/v1/comptes?page=-1,page", "/api/v1/comptes?size=101,size", "/api/v1/transactions?type=BIZARRE,type", "/api/v1/transactions?statut=BIZARRE,statut"})
    void parametreInvalide(String url, String champ) throws Exception {
        mvc.perform(get(url).header("X-API-Key", "dev-key-change-me")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value(champ));
    }

    @Test
    void jsonIllisible() throws Exception {
        mvc.perform(post("/api/v1/comptes/C-1/debits").header("X-API-Key", "dev-key-change-me").header("Idempotency-Key", "validation")
                        .contentType(MediaType.APPLICATION_JSON).content("{pas du json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Le corps de la requête est absent ou n'est pas un JSON valide"));
    }

    @Test
    void messagesEnFrancais() throws Exception {
        mvc.perform(post("/api/v1/comptes/C-1/debits").header("X-API-Key", "dev-key-change-me").header("Idempotency-Key", "validation").header("Accept-Language", "en")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(jsonPath("$.errors[*].message").value(hasItem("ne doit pas être nul")));
    }
}
