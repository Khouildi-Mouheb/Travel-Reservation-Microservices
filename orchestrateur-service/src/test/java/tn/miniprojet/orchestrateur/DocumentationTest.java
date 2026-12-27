package tn.miniprojet.orchestrateur;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "orchestrateur.reconciliation.interval-ms=3600000")
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import(ConfigDeTest.class)
class DocumentationTest {

    @Autowired
    MockMvc mvc;

    @Test
    void contratEtSwaggerUiSontAccessiblesSansJeton() throws Exception {
        mvc.perform(get("/openapi.yaml")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("openapi: 3.1.1")));
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }

    @Test
    void uneRouteMetierResteProtegee() throws Exception {
        mvc.perform(get("/sejours")).andExpect(status().isUnauthorized());
    }
}
