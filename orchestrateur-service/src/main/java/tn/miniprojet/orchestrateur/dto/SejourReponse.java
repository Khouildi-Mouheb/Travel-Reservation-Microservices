package tn.miniprojet.orchestrateur.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import tn.miniprojet.orchestrateur.model.Sejour;
import tn.miniprojet.orchestrateur.model.Statut;

public record SejourReponse(
        UUID id,
        String clientId,
        String cleIdempotence,
        Statut statut,
        String cause,
        String detail,
        Long volId,
        int nombrePlaces,
        Long chambreId,
        int nombreChambres,
        LocalDate dateDebut,
        LocalDate dateFin,
        String compteNumero,
        String resaVolId,
        String resaHotelId,
        String transactionId,
        BigDecimal montantVol,
        BigDecimal montantHotel,
        BigDecimal montantTotal,
        Long dureeMs,
        Instant creeA,
        Instant majA) {

    public static SejourReponse de(Sejour s) {
        return new SejourReponse(s.id, s.clientId, s.cleIdempotence, s.statut, s.cause, s.detail, s.volId,
                s.nombrePlaces, s.chambreId, s.nombreChambres, s.dateDebut, s.dateFin, s.compteNumero,
                s.resaVolId, s.resaHotelId, s.transactionId, s.montantVol, s.montantHotel,
                s.montantTotal(), s.dureeMs, s.creeA, s.majA);
    }
}
