package tn.miniprojet.hotel.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import tn.miniprojet.hotel.model.ReservationHotel;

public record ReservationReponse(
        String id,
        Long chambreId,
        int nombre,
        BigDecimal montantTotal,
        String statut,
        LocalDate dateDebut,
        LocalDate dateFin,
        long nuits,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'") LocalDateTime creeA,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'") LocalDateTime expireA,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'") LocalDateTime majA) {

    public static ReservationReponse de(ReservationHotel r) {
        return new ReservationReponse(r.getId(), r.getChambreId(), r.getNombre(), r.getMontantTotal(), r.getStatut(),
                r.getDateDebut(), r.getDateFin(), r.getNuits(), r.getCreeA(), r.getExpireA(), r.getMajA());
    }
}
