package tn.miniprojet.orchestrateur.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tn.miniprojet.orchestrateur.security.Jetons;

@RestController
public class AuthController {

    public record Connexion(@NotBlank @Size(max = 50) String clientId, @NotBlank @Size(max = 72) String clientSecret) {
    }

    private final Jetons jetons;

    public AuthController(Jetons jetons) {
        this.jetons = jetons;
    }

    @PostMapping("/auth/token")
    public ResponseEntity<Map<String, Object>> token(@Valid @RequestBody Connexion c) {
        String jeton = jetons.creer(c.clientId(), c.clientSecret())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Identifiants invalides"));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                Map.of("access_token", jeton, "token_type", "Bearer", "expires_in", Jetons.DUREE_SECONDES));
    }
}
