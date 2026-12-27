package tn.miniprojet.orchestrateur.client;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

public class ClientHttp {

    private static final Logger log = LoggerFactory.getLogger(ClientHttp.class);
    private static final long ATTENTE_MAX_MS = 2000;

    private final RestClient restClient;
    private final String cleApi;
    private final int maxTentatives;
    private final long delaiDeBaseMs;
    private final Pause pause;
    private final Alea alea;
    private final Map<ServiceDistant, String> urls = new EnumMap<>(ServiceDistant.class);
    private final Map<ServiceDistant, Disjoncteur> disjoncteurs = new EnumMap<>(ServiceDistant.class);
    private final Map<ServiceDistant, Cloisonnement> cloisonnements = new EnumMap<>(ServiceDistant.class);

    public ClientHttp(RestClient restClient, String cleApi, Map<ServiceDistant, String> urlsDesServices,
                      int maxTentatives, long delaiDeBaseMs, int seuilEchecs, Duration dureeOuverture,
                      int maxSimultanes, Clock clock, Pause pause, Alea alea) {
        this.restClient = restClient;
        this.cleApi = cleApi;
        this.maxTentatives = maxTentatives;
        this.delaiDeBaseMs = delaiDeBaseMs;
        this.pause = pause;
        this.alea = alea;
        for (ServiceDistant service : ServiceDistant.values()) {
            urls.put(service, urlsDesServices.get(service));
            disjoncteurs.put(service, new Disjoncteur(service.nom(), seuilEchecs, dureeOuverture, clock));
            cloisonnements.put(service, new Cloisonnement(maxSimultanes));
        }
    }

    public Disjoncteur disjoncteur(ServiceDistant service) {
        return disjoncteurs.get(service);
    }

    public Cloisonnement cloisonnement(ServiceDistant service) {
        return cloisonnements.get(service);
    }

    public ReponseService appeler(ServiceDistant service, HttpMethod methode, String chemin, Object corps,
                                  String cleIdempotence) {
        Disjoncteur disjoncteur = disjoncteurs.get(service);
        Cloisonnement cloisonnement = cloisonnements.get(service);
        String derniereErreur = "Aucune tentative";
        for (int tentative = 1; tentative <= maxTentatives; tentative++) {
            if (!disjoncteur.autoriserAppel()) {
                log.warn("Appel {} {} refusé : disjoncteur ouvert", service.nom(), chemin);
                return new ReponseService(0, null, "Disjoncteur ouvert pour le service " + service.nom(), tentative - 1);
            }
            if (!cloisonnement.essayerEntrer()) {
                log.warn("Appel {} {} refusé : trop d'appels simultanés", service.nom(), chemin);
                return new ReponseService(0, null, "Trop d'appels simultanés vers le service " + service.nom(), tentative - 1);
            }
            ReponseService reponse;
            try {
                reponse = essayer(service, methode, chemin, corps, cleIdempotence, tentative);
            } finally {
                cloisonnement.sortir();
            }
            if (reponse.reussie() || reponse.refusMetier()) {
                disjoncteur.enregistrerSucces();
                return reponse;
            }
            disjoncteur.enregistrerEchec();
            derniereErreur = reponse.erreur() != null ? reponse.erreur() : "Réponse " + reponse.statut();
            boolean reessayable = reponse.statut() == 0 || reponse.statut() == 502
                    || reponse.statut() == 503 || reponse.statut() == 504;
            if (!reessayable) {
                return reponse;
            }
            if (tentative < maxTentatives) {
                long attente = calculerAttente(tentative, reponse.retryAfterMs());
                log.warn("Appel {} {} échoué ({}), nouvelle tentative dans {} ms", service.nom(), chemin, derniereErreur, attente);
                pause.attendre(attente);
            }
        }
        return new ReponseService(0, null, derniereErreur, maxTentatives);
    }

    public boolean sonder(ServiceDistant service) {
        try {
            restClient.get().uri(URI.create(urls.get(service) + "/"))
                    .header("X-API-Key", cleApi)
                    .exchange((requete, reponse) -> reponse.getStatusCode().value());
            return true;
        } catch (RestClientException e) {
            return false;
        }
    }

    private ReponseService essayer(ServiceDistant service, HttpMethod methode, String chemin, Object corps,
                                   String cleIdempotence, int tentative) {
        try {
            RestClient.RequestBodySpec requete = restClient.method(methode)
                    .uri(URI.create(urls.get(service) + chemin))
                    .accept(MediaType.APPLICATION_JSON, MediaType.APPLICATION_PROBLEM_JSON)
                    .header("X-API-Key", cleApi);
            String correlation = MDC.get("correlationId");
            if (correlation != null) {
                requete.header("X-Correlation-ID", correlation);
            }
            if (cleIdempotence != null) {
                requete.header("Idempotency-Key", cleIdempotence);
            }
            if (corps != null) {
                requete.contentType(MediaType.APPLICATION_JSON).body(corps);
            }
            return requete.exchange((req, res) -> {
                int statut = res.getStatusCode().value();
                Object contenu = null;
                try {
                    contenu = res.bodyTo(Object.class);
                } catch (RuntimeException e) {
                    contenu = null;
                }
                return new ReponseService(statut, contenu, null, tentative, lireRetryAfter(res.getHeaders().getFirst("Retry-After")));
            });
        } catch (RestClientException e) {
            return new ReponseService(0, null, "Service injoignable ou trop lent : " + e.getMessage(), tentative);
        }
    }

    private long lireRetryAfter(String valeur) {
        if (valeur == null) {
            return 0;
        }
        try {
            return Long.parseLong(valeur.trim()) * 1000;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private long calculerAttente(int tentative, long retryAfterMs) {
        if (retryAfterMs > 0) {
            return Math.min(retryAfterMs, ATTENTE_MAX_MS);
        }
        double exponentielle = delaiDeBaseMs * Math.pow(2, tentative - 1);
        long avecGigue = Math.round(exponentielle * alea.facteurDeGigue());
        return Math.min(avecGigue, ATTENTE_MAX_MS);
    }
}
