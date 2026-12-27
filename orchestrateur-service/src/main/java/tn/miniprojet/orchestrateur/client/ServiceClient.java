package tn.miniprojet.orchestrateur.client;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Appels HTTP vers Vol, Hôtel et Paiement : délais, 3 tentatives et disjoncteur. */
@Component
public class ServiceClient {

    private static final int TENTATIVES = 3;
    private static final ParameterizedTypeReference<Map<String, Object>> JSON = new ParameterizedTypeReference<>() { };

    private final RestClient http;
    private final Map<ServiceDistant, String> urls;
    private final Map<ServiceDistant, Disjoncteur> disjoncteurs = new EnumMap<>(ServiceDistant.class);

    public ServiceClient(@Value("${services.vol}") String vol, @Value("${services.hotel}") String hotel,
                         @Value("${services.paiement}") String paiement, @Value("${services.api-key}") String cleApi) {
        var fabrique = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(1)).build());
        fabrique.setReadTimeout(Duration.ofSeconds(3));
        http = RestClient.builder().requestFactory(fabrique).defaultHeader("X-API-Key", cleApi).build();
        urls = Map.of(ServiceDistant.VOL, vol, ServiceDistant.HOTEL, hotel, ServiceDistant.PAIEMENT, paiement);
        for (ServiceDistant service : ServiceDistant.values()) {
            disjoncteurs.put(service, new Disjoncteur());
        }
    }

    public Reponse get(ServiceDistant service, String chemin) {
        return appeler(service, HttpMethod.GET, chemin, null, null);
    }

    /** La clé d'idempotence rend les nouvelles tentatives sans danger. */
    public Reponse post(ServiceDistant service, String chemin, Object corps, String cle) {
        return appeler(service, HttpMethod.POST, chemin, corps, cle);
    }

    public boolean disjoncteurOuvert(ServiceDistant service) {
        return disjoncteurs.get(service).ouvert();
    }

    public boolean joignable(ServiceDistant service) {
        return essayer(service, HttpMethod.GET, "/", null, null).statut() != 0;
    }

    private Reponse appeler(ServiceDistant service, HttpMethod methode, String chemin, Object corps, String cle) {
        long debut = System.nanoTime();
        Disjoncteur disjoncteur = disjoncteurs.get(service);
        Reponse reponse = new Reponse(0, Map.of("detail", "Disjoncteur ouvert pour le service " + service), 0, 0);
        int tentative = 0;
        while (tentative < TENTATIVES && !disjoncteur.ouvert()) {
            if (tentative > 0) {
                attendre(200L * tentative);
            }
            tentative++;
            reponse = essayer(service, methode, chemin, corps, cle);
            if (reponse.statut() != 0 && reponse.statut() < 500) {
                disjoncteur.succes();
                break;
            }
            disjoncteur.echec();
        }
        return new Reponse(reponse.statut(), reponse.corps(), tentative, (System.nanoTime() - debut) / 1_000_000);
    }

    private Reponse essayer(ServiceDistant service, HttpMethod methode, String chemin, Object corps, String cle) {
        try {
            var requete = http.method(methode).uri(URI.create(urls.get(service) + chemin));
            if (MDC.get("correlationId") != null) {
                requete.header("X-Correlation-ID", MDC.get("correlationId"));
            }
            if (cle != null) {
                requete.header("Idempotency-Key", cle);
            }
            if (corps != null) {
                requete.contentType(MediaType.APPLICATION_JSON).body(corps);
            }
            return requete.exchange((req, res) -> {
                Map<String, Object> json = null;
                try {
                    json = res.bodyTo(JSON);
                } catch (RestClientException e) {
                    // réponse sans JSON : seul le statut compte
                }
                return new Reponse(res.getStatusCode().value(), json == null ? Map.of() : json, 1, 0);
            });
        } catch (RestClientException e) {
            return new Reponse(0, Map.of(), 1, 0);
        }
    }

    private void attendre(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
