package tn.miniprojet.vol.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ReservationRequete(
        @NotNull @Positive Long volId,
        @NotNull @Min(1) @Max(10) Integer nombre) {
}
