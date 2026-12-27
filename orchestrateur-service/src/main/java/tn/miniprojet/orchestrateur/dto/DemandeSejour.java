package tn.miniprojet.orchestrateur.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Corps de POST /api/v1/sejours. */
public record DemandeSejour(
        @NotNull @Positive Long volId,
        @NotNull @Min(1) @Max(10) Integer nombrePlaces,
        @NotNull @Positive Long chambreId,
        @NotNull @Min(1) @Max(10) Integer nombreChambres,
        @NotNull LocalDate dateDebut,
        @NotNull LocalDate dateFin,
        @NotBlank @Size(max = 20)
        @Pattern(regexp = "[A-Za-z0-9-]*", message = "ne doit contenir que des lettres, des chiffres et des tirets")
        String compteNumero) {
}
