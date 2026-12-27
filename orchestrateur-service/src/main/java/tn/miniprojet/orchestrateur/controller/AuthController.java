package tn.miniprojet.orchestrateur.controller;

import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tn.miniprojet.orchestrateur.dto.Connexion;
import tn.miniprojet.orchestrateur.dto.JetonReponse;
import tn.miniprojet.orchestrateur.security.Jetons;

@RestController
public class AuthController {

    private final Jetons jetons;

    public AuthController(Jetons jetons) {
        this.jetons = jetons;
    }

    @PostMapping("/api/v1/auth/token")
    public ResponseEntity<JetonReponse> token(@Valid @RequestBody Connexion c) {
        String jeton = jetons.creer(c.clientId(), c.clientSecret())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Identifiants invalides"));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                new JetonReponse(jeton, "Bearer", Jetons.DUREE_SECONDES));
    }
}
