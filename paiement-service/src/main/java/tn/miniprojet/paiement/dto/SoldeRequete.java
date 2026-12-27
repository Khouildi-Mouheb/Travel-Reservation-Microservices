package tn.miniprojet.paiement.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;

public record SoldeRequete(
        @NotNull @PositiveOrZero @DecimalMax("1000000000")
        @Digits(integer = 10, fraction = 3, message = "doit avoir 3 décimales au plus et 10 chiffres au plus avant la virgule")
        BigDecimal solde) {

    public SoldeRequete {
        solde = solde == null ? null : solde.stripTrailingZeros();
    }
}
