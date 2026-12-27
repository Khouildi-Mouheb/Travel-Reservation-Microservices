package tn.miniprojet.vol;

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
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | numeroVol | ""
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | numeroVol | "   "
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | numeroVol | "xxxxxxxxxxx"
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | numeroVol | 12
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | numeroVol | ABSENT
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | depart | ""
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | depart | "   "
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | depart | "xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx"
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | depart | 12
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | depart | ABSENT
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | arrivee | ""
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | arrivee | "   "
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | arrivee | "xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx"
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | arrivee | 12
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | arrivee | ABSENT
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | dateDepart | "demain"
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | dateDepart | "2027-07-14"
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | dateDepart | ABSENT
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | nombreTotal | 0
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | nombreTotal | -1
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | nombreTotal | 1001
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | nombreTotal | "2"
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | nombreTotal | 1.5
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | nombreTotal | null
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | nombreTotal | ABSENT
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | prix | 0
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | prix | -1
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | prix | 1000001
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | prix | 1.2345
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | prix | "10"
            /api/v1/vols | {"numeroVol":"TU1","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":10,"prix":250.5} | prix | ABSENT
            /api/v1/reservations | {"volId":1,"nombre":1} | volId | 0
            /api/v1/reservations | {"volId":1,"nombre":1} | volId | -1
            /api/v1/reservations | {"volId":1,"nombre":1} | volId | "1"
            /api/v1/reservations | {"volId":1,"nombre":1} | volId | 1.5
            /api/v1/reservations | {"volId":1,"nombre":1} | volId | ABSENT
            /api/v1/reservations | {"volId":1,"nombre":1} | nombre | 0
            /api/v1/reservations | {"volId":1,"nombre":1} | nombre | -1
            /api/v1/reservations | {"volId":1,"nombre":1} | nombre | 11
            /api/v1/reservations | {"volId":1,"nombre":1} | nombre | "2"
            /api/v1/reservations | {"volId":1,"nombre":1} | nombre | 1.5
            /api/v1/reservations | {"volId":1,"nombre":1} | nombre | null
            /api/v1/reservations | {"volId":1,"nombre":1} | nombre | ABSENT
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
    @CsvSource({"/api/v1/vols?page=-1,page", "/api/v1/vols?size=101,size", "/api/v1/vols?page=abc,page", "/api/v1/vols/abc,id", "/api/v1/reservations?volId=0,volId", "/api/v1/reservations?statut=BIZARRE,statut"})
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
