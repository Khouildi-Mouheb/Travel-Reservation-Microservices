package tn.miniprojet.orchestrateur.model;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;

/** Corps de POST /sejours. */
public record DemandeSejour(
        @NotNull @Positive Long volId,
        @NotNull @Min(1) @Max(10) Integer nombrePlaces,
        @NotNull @Positive Long chambreId,
        @NotNull @Min(1) @Max(10) Integer nombreChambres,
        @NotNull LocalDate dateDebut,
        @NotNull LocalDate dateFin,
        @NotNull @Pattern(regexp = "[A-Za-z0-9-]{1,20}") String compteNumero) {

    @AssertTrue(message = "dateFin doit être après dateDebut")
    boolean isPeriodeValide() {
        return dateDebut == null || dateFin == null || dateFin.isAfter(dateDebut);
    }
}
