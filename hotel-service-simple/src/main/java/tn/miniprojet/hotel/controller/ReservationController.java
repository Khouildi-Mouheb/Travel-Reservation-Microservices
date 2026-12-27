package tn.miniprojet.hotel.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.miniprojet.hotel.dto.ReservationReponse;
import tn.miniprojet.hotel.dto.ReservationRequete;
import tn.miniprojet.hotel.model.ReservationHotel;
import tn.miniprojet.hotel.service.ReservationService;
import tn.miniprojet.hotel.service.ResultatReservation;

@RestController
@Validated
@RequestMapping(value = "/api/v1/reservations", produces = MediaType.APPLICATION_JSON_VALUE)
public class ReservationController {

    private final ReservationService service;

    public ReservationController(ReservationService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ReservationReponse> reserver(@RequestHeader(value = "Idempotency-Key", required = false) String cle,
                                                     @Valid @RequestBody ReservationRequete demande) {
        ResultatReservation resultat = service.reserver(cle, demande);
        ReservationHotel reservation = resultat.reservation();
        if (resultat.creee()) {
            return ResponseEntity.created(URI.create("/api/v1/reservations/" + reservation.getId())).body(ReservationReponse.de(reservation));
        }
        return ResponseEntity.ok(ReservationReponse.de(reservation));
    }

    @GetMapping("/{id}")
    public ReservationReponse lire(@PathVariable String id) {
        return ReservationReponse.de(service.lire(id));
    }

    @GetMapping
    public ResponseEntity<List<ReservationReponse>> lister(@RequestParam(required = false) @Positive Long chambreId,
                                                         @RequestParam(defaultValue = "")
                                                         @Pattern(regexp = "|EN_ATTENTE|CONFIRMEE|ANNULEE", message = "doit valoir EN_ATTENTE, CONFIRMEE, ANNULEE")
                                                         String statut,
                                                         @RequestParam(defaultValue = "") String cle,
                                                         @RequestParam(defaultValue = "0") @Min(0) @Max(1_000_000) int page,
                                                         @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        Page<ReservationHotel> resultat = service.lister(chambreId, statut, cle, page, size);
        return ResponseEntity.ok()
                .header("X-Total-Count", String.valueOf(resultat.getTotalElements()))
                .body(resultat.map(ReservationReponse::de).getContent());
    }

    @PostMapping("/{id}/confirmations")
    public ReservationReponse confirmer(@PathVariable String id) {
        return ReservationReponse.de(service.confirmer(id));
    }

    @PostMapping("/{id}/annulations")
    public ReservationReponse annuler(@PathVariable String id) {
        return ReservationReponse.de(service.annuler(id));
    }
}
