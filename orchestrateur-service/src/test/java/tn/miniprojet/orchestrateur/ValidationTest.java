package tn.miniprojet.orchestrateur;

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
import tn.miniprojet.orchestrateur.security.Jetons;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ValidationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    Jetons jetons;

    @ParameterizedTest(name = "{0} : {2} = {3}")
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | volId | 0
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | volId | -1
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | volId | "1"
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | volId | 1.5
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | volId | ABSENT
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | nombrePlaces | 0
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | nombrePlaces | -1
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | nombrePlaces | 11
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | nombrePlaces | "2"
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | nombrePlaces | 1.5
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | nombrePlaces | null
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | nombrePlaces | ABSENT
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | chambreId | 0
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | chambreId | -1
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | chambreId | "1"
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | chambreId | 1.5
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | chambreId | ABSENT
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | nombreChambres | 0
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | nombreChambres | -1
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | nombreChambres | 11
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | nombreChambres | "2"
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | nombreChambres | 1.5
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | nombreChambres | null
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | nombreChambres | ABSENT
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | dateDebut | "demain"
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | dateDebut | "2027-02-30"
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | dateDebut | ABSENT
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | dateFin | "demain"
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | dateFin | "2027-02-30"
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | dateFin | ABSENT
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | compteNumero | ""
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | compteNumero | "   "
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | compteNumero | "xxxxxxxxxxxxxxxxxxxxx"
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | compteNumero | 12
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | compteNumero | ABSENT
            /api/v1/sejours | {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14","dateFin":"2027-07-16","compteNumero":"C-1"} | compteNumero | "a/b"
            /api/v1/auth/token | {"clientId":"client-demo","clientSecret":"x"} | clientId | ""
            /api/v1/auth/token | {"clientId":"client-demo","clientSecret":"x"} | clientId | "   "
            /api/v1/auth/token | {"clientId":"client-demo","clientSecret":"x"} | clientId | "xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx"
            /api/v1/auth/token | {"clientId":"client-demo","clientSecret":"x"} | clientId | 12
            /api/v1/auth/token | {"clientId":"client-demo","clientSecret":"x"} | clientId | ABSENT
            /api/v1/auth/token | {"clientId":"client-demo","clientSecret":"x"} | clientSecret | ""
            /api/v1/auth/token | {"clientId":"client-demo","clientSecret":"x"} | clientSecret | "   "
            /api/v1/auth/token | {"clientId":"client-demo","clientSecret":"x"} | clientSecret | "xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx"
            /api/v1/auth/token | {"clientId":"client-demo","clientSecret":"x"} | clientSecret | 12
            /api/v1/auth/token | {"clientId":"client-demo","clientSecret":"x"} | clientSecret | ABSENT
            """)
    void champInvalide(String chemin, String valide, String champ, String valeur) throws Exception {
        String corps = "ABSENT".equals(valeur)
                ? valide.replaceAll("\"" + champ + "\":(\"[^\"]*\"|[^,}]+),?", "").replace(",}", "}")
                : valide.replaceAll("\"" + champ + "\":(\"[^\"]*\"|[^,}]+)", "\"" + champ + "\":" + valeur);
        mvc.perform(post(chemin).header("Authorization", "Bearer " + jetons.creer("client-demo", "Demo-Client-1").orElseThrow()).header("Idempotency-Key", "validation")
                        .contentType(MediaType.APPLICATION_JSON).content(corps))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.errors[*].field").value(hasItem(champ)))
                .andExpect(jsonPath("$.errors[0].message").isNotEmpty())
                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    @ParameterizedTest
    @CsvSource({"/api/v1/sejours?page=-1,page", "/api/v1/sejours?size=101,size", "/api/v1/sejours?statut=BIZARRE,statut", "/api/v1/sejours/abc,id"})
    void parametreInvalide(String url, String champ) throws Exception {
        mvc.perform(get(url).header("Authorization", "Bearer " + jetons.creer("client-demo", "Demo-Client-1").orElseThrow())).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value(champ));
    }

    @Test
    void jsonIllisible() throws Exception {
        mvc.perform(post("/api/v1/sejours").header("Authorization", "Bearer " + jetons.creer("client-demo", "Demo-Client-1").orElseThrow()).header("Idempotency-Key", "validation")
                        .contentType(MediaType.APPLICATION_JSON).content("{pas du json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Le corps de la requête est absent ou n'est pas un JSON valide"));
    }

    @Test
    void messagesEnFrancais() throws Exception {
        mvc.perform(post("/api/v1/sejours").header("Authorization", "Bearer " + jetons.creer("client-demo", "Demo-Client-1").orElseThrow()).header("Idempotency-Key", "validation").header("Accept-Language", "en")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(jsonPath("$.errors[*].message").value(hasItem("ne doit pas être nul")));
    }

    @Test
    void cleDIdempotenceObligatoireEtLimitee() throws Exception {
        String jeton = "Bearer " + jetons.creer("client-demo", "Demo-Client-1").orElseThrow();
        String corps = """
                {"volId":1,"nombrePlaces":1,"chambreId":1,"nombreChambres":1,"dateDebut":"2027-07-14",
                 "dateFin":"2027-07-16","compteNumero":"C-1"}""";
        mvc.perform(post("/api/v1/sejours").header("Authorization", jeton)
                        .contentType(MediaType.APPLICATION_JSON).content(corps))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("Idempotency-Key"));
        mvc.perform(post("/api/v1/sejours").header("Authorization", jeton).header("Idempotency-Key", "x".repeat(91))
                        .contentType(MediaType.APPLICATION_JSON).content(corps))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("Idempotency-Key"));
    }
}
