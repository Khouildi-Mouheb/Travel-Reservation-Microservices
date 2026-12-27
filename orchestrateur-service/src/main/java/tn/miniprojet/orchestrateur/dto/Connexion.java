package tn.miniprojet.orchestrateur.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Corps de POST /api/v1/auth/token. */
public record Connexion(
        @NotBlank @Size(max = 50) String clientId,
        @NotBlank @Size(max = 72) String clientSecret) {
}
