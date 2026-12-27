package tn.miniprojet.hotel.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;

public record ReservationRequete(
        @NotNull @Positive Long chambreId,
        @NotNull @Min(1) @Max(10) Integer nombre,
        @NotNull LocalDate dateDebut,
        @NotNull LocalDate dateFin) {
}
