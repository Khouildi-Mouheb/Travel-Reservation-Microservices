package tn.miniprojet.hotel.controller;

import java.net.URI;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.miniprojet.hotel.model.ReservationHotel;
import tn.miniprojet.hotel.service.ReservationService;
import tn.miniprojet.hotel.service.ResultatReservation;

@RestController
@RequestMapping(value = "/reservations", produces = MediaType.APPLICATION_JSON_VALUE)
public class ReservationController {

    private final ReservationService service;

    public ReservationController(ReservationService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ReservationHotel> reserver(@RequestHeader(value = "Idempotency-Key", required = false) String cle,
                                                     @RequestBody Map<String, Object> corps) {
        ResultatReservation resultat = service.reserver(cle, corps);
        ReservationHotel reservation = resultat.reservation();
        if (resultat.creee()) {
            return ResponseEntity.created(URI.create("/reservations/" + reservation.getId())).body(reservation);
        }
        return ResponseEntity.ok(reservation);
    }

    @GetMapping("/{id}")
    public ReservationHotel lire(@PathVariable String id) {
        return service.lire(id);
    }

    @GetMapping
    public ResponseEntity<List<ReservationHotel>> lister(@RequestParam(required = false) String chambreId,
                                                         @RequestParam(required = false) String statut,
                                                         @RequestParam(required = false) String cle,
                                                         @RequestParam(required = false) String page,
                                                         @RequestParam(required = false) String size) {
        Page<ReservationHotel> resultat = service.lister(chambreId, statut, cle, page, size);
        return ResponseEntity.ok()
                .header("X-Total-Count", String.valueOf(resultat.getTotalElements()))
                .body(resultat.getContent());
    }

    @PostMapping("/{id}/confirmations")
    public ReservationHotel confirmer(@PathVariable String id) {
        return service.confirmer(id);
    }

    @PostMapping("/{id}/annulations")
    public ReservationHotel annuler(@PathVariable String id) {
        return service.annuler(id);
    }
}
