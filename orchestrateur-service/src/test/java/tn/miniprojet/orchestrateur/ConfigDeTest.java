package tn.miniprojet.orchestrateur;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tn.miniprojet.orchestrateur.client.Alea;
import tn.miniprojet.orchestrateur.client.Pause;

@TestConfiguration
public class ConfigDeTest {

    public static final java.time.Instant DEPART = java.time.Instant.parse("2027-06-01T10:00:00Z");

    public static class PausesEnregistrees implements Pause {

        private final List<Long> attentes = new ArrayList<>();
        private final MutableClock horloge;
        private long sautEnSecondes = 0;

        public PausesEnregistrees(MutableClock horloge) {
            this.horloge = horloge;
        }

        @Override
        public void attendre(long millisecondes) {
            attentes.add(millisecondes);
            if (sautEnSecondes > 0) {
                horloge.avancer(java.time.Duration.ofSeconds(sautEnSecondes));
                sautEnSecondes = 0;
            }
        }

        public List<Long> attentes() {
            return attentes;
        }

        public void sauterAuProchainAppel(long secondes) {
            this.sautEnSecondes = secondes;
        }

        public void vider() {
            attentes.clear();
            sautEnSecondes = 0;
        }
    }

    public static class ServeurSimule {

        private final RestClient.Builder constructeur = RestClient.builder();
        private final MockRestServiceServer serveur = MockRestServiceServer.bindTo(constructeur).build();
        private final RestClient restClient = constructeur.build();

        public MockRestServiceServer serveur() {
            return serveur;
        }

        public RestClient restClient() {
            return restClient;
        }
    }

    @Bean
    public ServeurSimule serveurSimule() {
        return new ServeurSimule();
    }

    @Bean
    @Primary
    public RestClient restClientDeTest(ServeurSimule serveurSimule) {
        return serveurSimule.restClient();
    }

    @Bean
    public MockRestServiceServer mockRestServiceServer(ServeurSimule serveurSimule) {
        return serveurSimule.serveur();
    }

    @Bean
    @Primary
    public MutableClock horlogeModifiable() {
        return new MutableClock(DEPART);
    }

    @Bean
    @Primary
    public PausesEnregistrees pausesEnregistrees(MutableClock horloge) {
        return new PausesEnregistrees(horloge);
    }

    @Bean
    @Primary
    public Alea aleaFixe() {
        return () -> 1.0;
    }
}
