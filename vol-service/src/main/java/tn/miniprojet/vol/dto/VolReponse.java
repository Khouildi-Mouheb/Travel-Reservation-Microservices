package tn.miniprojet.vol.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import tn.miniprojet.vol.model.Vol;

public record VolReponse(
        Long id,
        String numeroVol,
        String depart,
        String arrivee,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'") LocalDateTime dateDepart,
        int nombreTotal,
        int nombreDispo,
        BigDecimal prix) {

    public static VolReponse de(Vol vol) {
        return new VolReponse(vol.getId(), vol.getNumeroVol(), vol.getDepart(), vol.getArrivee(), vol.getDateDepart(),
                vol.getNombreTotal(), vol.getNombreDispo(), vol.getPrix());
    }
}
