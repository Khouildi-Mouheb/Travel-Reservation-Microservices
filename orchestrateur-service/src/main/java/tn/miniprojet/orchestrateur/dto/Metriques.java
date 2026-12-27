package tn.miniprojet.orchestrateur.dto;

import java.util.List;

/** Mesures calculées à partir des tables sejour et etape_sejour. */
public record Metriques(List<MesureSejour> sejours, List<MesureEtape> etapes) {

    public record MesureSejour(String statut, String cause, long nombre, Long dureeMoyenneMs) {
    }

    public record MesureEtape(String etape, long appels, long succes, long refus, long pannes, long tentatives,
                              long dureeMoyenneMs, long dureeMaxMs) {
    }
}
