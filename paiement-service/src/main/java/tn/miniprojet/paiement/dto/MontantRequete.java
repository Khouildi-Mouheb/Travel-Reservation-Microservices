package tn.miniprojet.paiement.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

public record MontantRequete(
        @NotNull @Positive @DecimalMax("1000000")
        @Digits(integer = 7, fraction = 3, message = "doit avoir 3 décimales au plus et 7 chiffres au plus avant la virgule")
        BigDecimal montant) {

    public MontantRequete {
        montant = montant == null ? null : montant.stripTrailingZeros();
    }
}
