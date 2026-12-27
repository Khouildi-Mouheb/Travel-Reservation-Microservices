package tn.miniprojet.paiement.dto;

import java.math.BigDecimal;
import tn.miniprojet.paiement.model.Compte;

public record CompteReponse(
        String numero,
        BigDecimal solde) {

    public static CompteReponse de(Compte compte) {
        return new CompteReponse(compte.getNumero(), compte.getSolde());
    }
}
