package tn.miniprojet.vol.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import tn.miniprojet.vol.model.ReservationVol;

public record ReservationReponse(
        String id,
        Long volId,
        int nombre,
        BigDecimal montantTotal,
        String statut,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'") LocalDateTime creeA,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'") LocalDateTime expireA,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'") LocalDateTime majA) {

    public static ReservationReponse de(ReservationVol r) {
        return new ReservationReponse(r.getId(), r.getVolId(), r.getNombre(), r.getMontantTotal(), r.getStatut(),
                r.getCreeA(), r.getExpireA(), r.getMajA());
    }
}
