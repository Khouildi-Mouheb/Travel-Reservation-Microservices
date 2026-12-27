package tn.miniprojet.hotel.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record ChambreRequete(
        @NotBlank @Size(max = 30) String type,
        @NotNull @Min(1) @Max(20) Integer capacite,
        @NotNull @Min(1) @Max(1000) Integer nombreTotal,
        @NotNull @Positive @DecimalMax("1000000")
        @Digits(integer = 7, fraction = 3, message = "doit avoir 3 décimales au plus et 7 chiffres au plus avant la virgule")
        BigDecimal prix) {

    public ChambreRequete {
        type = type == null ? null : type.trim();
        prix = prix == null ? null : prix.stripTrailingZeros();
    }
}
