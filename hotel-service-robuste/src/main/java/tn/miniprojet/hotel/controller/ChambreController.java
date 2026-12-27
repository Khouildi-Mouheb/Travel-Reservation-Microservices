package tn.miniprojet.hotel.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.miniprojet.hotel.dto.ChambreReponse;
import tn.miniprojet.hotel.dto.ChambreRequete;
import tn.miniprojet.hotel.dto.DisponibiliteReponse;
import tn.miniprojet.hotel.model.Chambre;
import tn.miniprojet.hotel.service.ChambreService;

@RestController
@Validated
@RequestMapping(value = "/api/v1/chambres", produces = MediaType.APPLICATION_JSON_VALUE)
public class ChambreController {

    private final ChambreService service;

    public ChambreController(ChambreService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ChambreReponse> creer(@Valid @RequestBody ChambreRequete demande) {
        Chambre chambre = service.creer(demande);
        return ResponseEntity.created(URI.create("/api/v1/chambres/" + chambre.getId())).body(ChambreReponse.de(chambre));
    }

    @GetMapping
    public ResponseEntity<List<ChambreReponse>> lister(@RequestParam(required = false) String type,
                                                @RequestParam(defaultValue = "0") @Min(0) @Max(1000) int capaciteMin,
                                                @RequestParam(defaultValue = "0") @Min(0) @Max(1_000_000) int page,
                                                @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        Page<Chambre> resultat = service.lister(type, capaciteMin, page, size);
        return ResponseEntity.ok()
                .header("X-Total-Count", String.valueOf(resultat.getTotalElements()))
                .body(resultat.map(ChambreReponse::de).getContent());
    }

    @GetMapping("/{id}")
    public ChambreReponse lire(@PathVariable Long id) {
        return ChambreReponse.de(service.lire(id));
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ChambreReponse remplacer(@PathVariable Long id, @Valid @RequestBody ChambreRequete demande) {
        return ChambreReponse.de(service.remplacer(id, demande));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> supprimer(@PathVariable Long id) {
        service.supprimer(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/disponibilites")
    public List<DisponibiliteReponse> disponibilites(@PathVariable Long id,
                                                    @RequestParam LocalDate debut,
                                                    @RequestParam LocalDate fin) {
        return service.disponibilites(id, debut, fin);
    }
}
