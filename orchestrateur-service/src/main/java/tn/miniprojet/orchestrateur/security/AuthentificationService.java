package tn.miniprojet.orchestrateur.security;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tn.miniprojet.orchestrateur.service.Saisie;

@Service
public class AuthentificationService {

    private static final Logger log = LoggerFactory.getLogger(AuthentificationService.class);

    private final ClientsProprietes proprietes;
    private final JetonService jetons;
    private final LimiteurTentatives limiteur;
    private final BCryptPasswordEncoder encodeur = new BCryptPasswordEncoder();
    private final String hashFactice = encodeur.encode(UUID.randomUUID().toString());

    public AuthentificationService(ClientsProprietes proprietes, JetonService jetons, LimiteurTentatives limiteur) {
        this.proprietes = proprietes;
        this.jetons = jetons;
        this.limiteur = limiteur;
    }

    public Map<String, Object> authentifier(Map<String, Object> corps, String adresse) {
        String identifiant = texte(corps, "clientId");
        String secret = texte(corps, "clientSecret");
        String cleClient = "client:" + identifiant;
        String cleAdresse = "ip:" + adresse;
        verifierLimite(cleClient, cleAdresse);

        ClientsProprietes.Compte compte = proprietes.getClients().get(identifiant);
        String hash = compte == null || compte.getSecretHash() == null ? hashFactice : compte.getSecretHash();
        boolean correct = encodeur.matches(secret, hash) && compte != null;
        if (!correct) {
            limiteur.enregistrerEchec(cleClient);
            limiteur.enregistrerEchec(cleAdresse);
            log.warn("Échec d'authentification pour un client");
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Identifiants invalides");
        }
        limiteur.reinitialiser(cleClient);
        Set<String> roles = new LinkedHashSet<>(compte.getRoles());
        log.info("Jeton émis pour le client {}", identifiant);
        return Map.of("access_token", jetons.emettre(identifiant, roles), "token_type", "Bearer",
                "expires_in", jetons.dureeSecondes());
    }

    private void verifierLimite(String cleClient, String cleAdresse) {
        OptionalLong parClient = limiteur.attenteRestante(cleClient);
        OptionalLong parAdresse = limiteur.attenteRestante(cleAdresse);
        if (parClient.isPresent() || parAdresse.isPresent()) {
            long attente = Math.max(parClient.orElse(0), parAdresse.orElse(0));
            log.warn("Trop de tentatives de connexion, nouvel essai possible dans {} s", attente);
            throw new TropDeTentativesException(attente);
        }
    }

    private String texte(Map<String, Object> corps, String champ) {
        Object valeur = corps.get(champ);
        if (!(valeur instanceof String texte) || texte.isBlank() || texte.length() > 100) {
            throw Saisie.erreur("Le champ '" + champ + "' est obligatoire (texte de 1 à 100 caractères)");
        }
        return texte;
    }
}
