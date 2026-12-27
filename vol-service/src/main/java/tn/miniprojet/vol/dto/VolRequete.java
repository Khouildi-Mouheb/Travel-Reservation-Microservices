package tn.miniprojet.vol.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record VolRequete(
        @NotBlank @Size(max = 10) String numeroVol,
        @NotBlank @Size(max = 50) String depart,
        @NotBlank @Size(max = 50) String arrivee,
        @NotNull OffsetDateTime dateDepart,
        @NotNull @Min(1) @Max(1000) Integer nombreTotal,
        @NotNull @Positive @DecimalMax("1000000")
        @Digits(integer = 7, fraction = 3, message = "doit avoir 3 décimales au plus et 7 chiffres au plus avant la virgule")
        BigDecimal prix) {

    public VolRequete {
        numeroVol = numeroVol == null ? null : numeroVol.trim();
        depart = depart == null ? null : depart.trim();
        arrivee = arrivee == null ? null : arrivee.trim();
        prix = prix == null ? null : prix.stripTrailingZeros();
    }
}
