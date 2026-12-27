package tn.miniprojet.hotel.dto;

import java.time.LocalDate;

public record DisponibiliteReponse(
        LocalDate nuit,
        long reservees,
        long disponibles) {
}
