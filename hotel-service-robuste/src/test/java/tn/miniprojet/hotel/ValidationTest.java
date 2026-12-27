package tn.miniprojet.hotel;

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
            /api/v1/chambres | {"type":"Double","capacite":2,"nombreTotal":4,"prix":100} | type | ""
            /api/v1/chambres | {"type":"Double","capacite":2,"nombreTotal":4,"prix":100} | type | "   "
            /api/v1/chambres | {"type":"Double","capacite":2,"nombreTotal":4,"prix":100} | type | "xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx"
            /api/v1/chambres | {"type":"Double","capacite":2,"nombreTotal":4,"prix":100} | type | 12
            /api/v1/chambres | {"type":"Double","capacite":2,"nombreTotal":4,"prix":100} | type | ABSENT
            /api/v1/chambres | {"type":"Double","capacite":2,"nombreTotal":4,"prix":100} | capacite | 0
            /api/v1/chambres | {"type":"Double","capacite":2,"nombreTotal":4,"prix":100} | capacite | -1
            /api/v1/chambres | {"type":"Double","capacite":2,"nombreTotal":4,"prix":100} | capacite | 21
            /api/v1/chambres | {"type":"Double","capacite":2,"nombreTotal":4,"prix":100} | capacite | "2"
            /api/v1/chambres | {"type":"Double","capacite":2,"nombreTotal":4,"prix":100} | capacite | 1.5
            /api/v1/chambres | {"type":"Double","capacite":2,"nombreTotal":4,"prix":100} | capacite | null
            /api/v1/chambres | {"type":"Double","capacite":2,"nombreTotal":4,"prix":100} | capacite | ABSENT
            /api/v1/chambres | {"type":"Double","capacite":2,"nombreTotal":4,"prix":100} | nombreTotal | 0
            /api/v1/chambres | {"type":"Double","capacite":2,"nombreTotal":4,"prix":100} | nombreTotal | -1
            /api/v1/chambres | {"type":"Double","capacite":2,"nombreTotal":4,"prix":100} | nombreTotal | 1001
            /api/v1/chambres | {"type":"Double","capacite":2,"nombreTotal":4,"prix":100} | nombreTotal | "2"
            /api/v1/chambres | {"type":"Double","capacite":2,"nombreTotal":4,"prix":100} | nombreTotal | 1.5
            /api/v1/chambres | {"type":"Double","capacite":2,"nombreTotal":4,"prix":100} | nombreTotal | null
            /api/v1/chambres | {"type":"Double","capacite":2,"nombreTotal":4,"prix":100} | nombreTotal | ABSENT
            /api/v1/chambres | {"type":"Double","capacite":2,"nombreTotal":4,"prix":100} | prix | 0
            /api/v1/chambres | {"type":"Double","capacite":2,"nombreTotal":4,"prix":100} | prix | -1
            /api/v1/chambres | {"type":"Double","capacite":2,"nombreTotal":4,"prix":100} | prix | 1000001
            /api/v1/chambres | {"type":"Double","capacite":2,"nombreTotal":4,"prix":100} | prix | 1.2345
            /api/v1/chambres | {"type":"Double","capacite":2,"nombreTotal":4,"prix":100} | prix | "10"
            /api/v1/chambres | {"type":"Double","capacite":2,"nombreTotal":4,"prix":100} | prix | ABSENT
            /api/v1/reservations | {"chambreId":1,"nombre":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16"} | chambreId | 0
            /api/v1/reservations | {"chambreId":1,"nombre":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16"} | chambreId | -1
            /api/v1/reservations | {"chambreId":1,"nombre":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16"} | chambreId | "1"
            /api/v1/reservations | {"chambreId":1,"nombre":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16"} | chambreId | 1.5
            /api/v1/reservations | {"chambreId":1,"nombre":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16"} | chambreId | ABSENT
            /api/v1/reservations | {"chambreId":1,"nombre":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16"} | nombre | 0
            /api/v1/reservations | {"chambreId":1,"nombre":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16"} | nombre | -1
            /api/v1/reservations | {"chambreId":1,"nombre":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16"} | nombre | 11
            /api/v1/reservations | {"chambreId":1,"nombre":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16"} | nombre | "2"
            /api/v1/reservations | {"chambreId":1,"nombre":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16"} | nombre | 1.5
            /api/v1/reservations | {"chambreId":1,"nombre":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16"} | nombre | null
            /api/v1/reservations | {"chambreId":1,"nombre":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16"} | nombre | ABSENT
            /api/v1/reservations | {"chambreId":1,"nombre":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16"} | dateDebut | "demain"
            /api/v1/reservations | {"chambreId":1,"nombre":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16"} | dateDebut | "2027-02-30"
            /api/v1/reservations | {"chambreId":1,"nombre":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16"} | dateDebut | ABSENT
            /api/v1/reservations | {"chambreId":1,"nombre":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16"} | dateDebut | 20270714
            /api/v1/reservations | {"chambreId":1,"nombre":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16"} | dateFin | "demain"
            /api/v1/reservations | {"chambreId":1,"nombre":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16"} | dateFin | "2027-02-30"
            /api/v1/reservations | {"chambreId":1,"nombre":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16"} | dateFin | ABSENT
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
    @CsvSource({"/api/v1/chambres?capaciteMin=-1,capaciteMin", "/api/v1/chambres?size=0,size", "/api/v1/chambres/abc,id", "/api/v1/reservations?chambreId=0,chambreId", "/api/v1/reservations?statut=BIZARRE,statut", "/api/v1/chambres/1/disponibilites?debut=2027-07-14,fin", "/api/v1/chambres/1/disponibilites?debut=x&fin=2027-07-14,debut"})
    void parametreInvalide(String url, String champ) throws Exception {
        mvc.perform(get(url).header("X-API-Key", "dev-key-change-me")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value(champ));
    }

    @Test
    void jsonIllisible() throws Exception {
        mvc.perform(post("/api/v1/reservations").header("X-API-Key", "dev-key-change-me").header("Idempotency-Key", "validation")
                        .contentType(MediaType.APPLICATION_JSON).content("{pas du json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Le corps de la requête est absent ou n'est pas un JSON valide"));
    }

    @Test
    void messagesEnFrancais() throws Exception {
        mvc.perform(post("/api/v1/reservations").header("X-API-Key", "dev-key-change-me").header("Idempotency-Key", "validation").header("Accept-Language", "en")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(jsonPath("$.errors[*].message").value(hasItem("ne doit pas être nul")));
    }
}
