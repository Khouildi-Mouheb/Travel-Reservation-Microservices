package tn.miniprojet.vol.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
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
import tn.miniprojet.vol.dto.VolReponse;
import tn.miniprojet.vol.dto.VolRequete;
import tn.miniprojet.vol.model.Vol;
import tn.miniprojet.vol.service.VolService;

@RestController
@Validated
@RequestMapping(value = "/api/v1/vols", produces = MediaType.APPLICATION_JSON_VALUE)
public class VolController {

    private final VolService service;

    public VolController(VolService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<VolReponse> creer(@Valid @RequestBody VolRequete demande) {
        Vol vol = service.creer(demande);
        return ResponseEntity.created(URI.create("/api/v1/vols/" + vol.getId())).body(VolReponse.de(vol));
    }

    @GetMapping
    public ResponseEntity<List<VolReponse>> lister(@RequestParam(required = false) String depart,
                                            @RequestParam(required = false) String arrivee,
                                            @RequestParam(defaultValue = "0") @Min(0) @Max(1_000_000) int page,
                                            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        Page<Vol> resultat = service.lister(depart, arrivee, page, size);
        return ResponseEntity.ok()
                .header("X-Total-Count", String.valueOf(resultat.getTotalElements()))
                .body(resultat.map(VolReponse::de).getContent());
    }

    @GetMapping("/{id}")
    public VolReponse lire(@PathVariable Long id) {
        return VolReponse.de(service.lire(id));
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public VolReponse remplacer(@PathVariable Long id, @Valid @RequestBody VolRequete demande) {
        return VolReponse.de(service.remplacer(id, demande));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> supprimer(@PathVariable Long id) {
        service.supprimer(id);
        return ResponseEntity.noContent().build();
    }
}
