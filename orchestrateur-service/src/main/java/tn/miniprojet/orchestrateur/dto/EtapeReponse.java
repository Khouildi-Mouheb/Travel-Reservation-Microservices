package tn.miniprojet.orchestrateur.dto;

import java.time.Instant;
import java.util.UUID;
import tn.miniprojet.orchestrateur.model.EtapeSejour;

public record EtapeReponse(
        Long id,
        UUID sejourId,
        String etape,
        String resultat,
        Integer httpStatus,
        String detail,
        int tentatives,
        long dureeMs,
        Instant creeA) {

    public static EtapeReponse de(EtapeSejour e) {
        return new EtapeReponse(e.id, e.sejourId, e.etape, e.resultat, e.httpStatus, e.detail, e.tentatives, e.dureeMs, e.creeA);
    }
}
