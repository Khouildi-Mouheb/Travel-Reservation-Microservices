package tn.miniprojet.paiement.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import tn.miniprojet.paiement.model.TransactionPaiement;

public record TransactionReponse(
        String id,
        String compteNumero,
        String type,
        BigDecimal montant,
        String statut,
        BigDecimal soldeApres,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'") LocalDateTime creeA,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'") LocalDateTime majA) {

    public static TransactionReponse de(TransactionPaiement t) {
        return new TransactionReponse(t.getId(), t.getCompteNumero(), t.getType(), t.getMontant(), t.getStatut(),
                t.getSoldeApres(), t.getCreeA(), t.getMajA());
    }
}
