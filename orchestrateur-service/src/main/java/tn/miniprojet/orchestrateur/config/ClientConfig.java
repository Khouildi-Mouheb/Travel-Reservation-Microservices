package tn.miniprojet.orchestrateur.config;

import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tn.miniprojet.orchestrateur.client.Alea;
import tn.miniprojet.orchestrateur.client.ClientHttp;
import tn.miniprojet.orchestrateur.client.Pause;
import tn.miniprojet.orchestrateur.client.ServiceDistant;

@Configuration
public class ClientConfig {

    @Bean
    public RestClient restClientDistant(@Value("${orchestrateur.http.connect-timeout-ms:1000}") long delaiConnexionMs,
                                        @Value("${orchestrateur.http.read-timeout-ms:3000}") long delaiLectureMs) {
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofMillis(delaiConnexionMs))
                .build();
        JdkClientHttpRequestFactory fabrique = new JdkClientHttpRequestFactory(httpClient);
        fabrique.setReadTimeout(Duration.ofMillis(delaiLectureMs));
        return RestClient.builder().requestFactory(fabrique).build();
    }

    @Bean
    public Pause pause() {
        return millisecondes -> {
            try {
                Thread.sleep(millisecondes);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
    }

    @Bean
    public Alea alea() {
        return () -> 0.5 + ThreadLocalRandom.current().nextDouble();
    }

    @Bean
    public ClientHttp clientHttp(RestClient restClient, Clock clock, Pause pause, Alea alea,
                                 @Value("${security.service-api-key:dev-key-change-me}") String cleService,
                                 @Value("${orchestrateur.vol.url}") String urlVol,
                                 @Value("${orchestrateur.hotel.url}") String urlHotel,
                                 @Value("${orchestrateur.paiement.url}") String urlPaiement,
                                 @Value("${orchestrateur.retry.max-attempts:3}") int maxTentatives,
                                 @Value("${orchestrateur.retry.base-delay-ms:200}") long delaiDeBaseMs,
                                 @Value("${orchestrateur.breaker.failure-threshold:5}") int seuilEchecs,
                                 @Value("${orchestrateur.breaker.open-seconds:20}") long secondesOuverture,
                                 @Value("${orchestrateur.bulkhead.max-concurrent:10}") int maxSimultanes) {
        Map<ServiceDistant, String> urls = new EnumMap<>(ServiceDistant.class);
        urls.put(ServiceDistant.VOL, urlVol);
        urls.put(ServiceDistant.HOTEL, urlHotel);
        urls.put(ServiceDistant.PAIEMENT, urlPaiement);
        return new ClientHttp(restClient, cleService, urls, maxTentatives, delaiDeBaseMs, seuilEchecs,
                Duration.ofSeconds(secondesOuverture), maxSimultanes, clock, pause, alea);
    }
}
