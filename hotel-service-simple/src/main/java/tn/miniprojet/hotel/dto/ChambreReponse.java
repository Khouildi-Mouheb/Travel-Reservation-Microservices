package tn.miniprojet.hotel.dto;

import java.math.BigDecimal;
import tn.miniprojet.hotel.model.Chambre;

public record ChambreReponse(
        Long id,
        String type,
        int capacite,
        int nombreTotal,
        int nombreDispo,
        BigDecimal prix) {

    public static ChambreReponse de(Chambre chambre) {
        return new ChambreReponse(chambre.getId(), chambre.getType(), chambre.getCapacite(), chambre.getNombreTotal(),
                chambre.getNombreDispo(), chambre.getPrix());
    }
}
