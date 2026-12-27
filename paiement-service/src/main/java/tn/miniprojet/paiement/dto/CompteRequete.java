package tn.miniprojet.paiement.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CompteRequete(
        @NotBlank @Size(max = 20)
        @Pattern(regexp = "[A-Za-z0-9-]*", message = "ne doit contenir que des lettres, des chiffres et des tirets")
        String numero,
        @NotNull @PositiveOrZero @DecimalMax("1000000000")
        @Digits(integer = 10, fraction = 3, message = "doit avoir 3 décimales au plus et 10 chiffres au plus avant la virgule")
        BigDecimal solde) {

    public CompteRequete {
        numero = numero == null ? null : numero.trim();
        solde = solde == null ? null : solde.stripTrailingZeros();
    }
}
