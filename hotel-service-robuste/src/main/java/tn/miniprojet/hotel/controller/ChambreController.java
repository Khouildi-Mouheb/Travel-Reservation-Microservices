package tn.miniprojet.hotel.controller;

import java.net.URI;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.miniprojet.hotel.model.Chambre;
import tn.miniprojet.hotel.service.ChambreService;

@RestController
@RequestMapping(value = "/chambres", produces = MediaType.APPLICATION_JSON_VALUE)
public class ChambreController {

    private final ChambreService service;

    public ChambreController(ChambreService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Chambre> creer(@RequestBody Map<String, Object> corps) {
        Chambre chambre = service.creer(corps);
        return ResponseEntity.created(URI.create("/chambres/" + chambre.getId())).body(chambre);
    }

    @GetMapping
    public ResponseEntity<List<Chambre>> lister(@RequestParam(required = false) String type,
                                                @RequestParam(required = false) String capaciteMin,
                                                @RequestParam(required = false) String page,
                                                @RequestParam(required = false) String size) {
        Page<Chambre> resultat = service.lister(type, capaciteMin, page, size);
        return ResponseEntity.ok()
                .header("X-Total-Count", String.valueOf(resultat.getTotalElements()))
                .body(resultat.getContent());
    }

    @GetMapping("/{id}")
    public Chambre lire(@PathVariable Long id) {
        return service.lire(id);
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Chambre remplacer(@PathVariable Long id, @RequestBody Map<String, Object> corps) {
        return service.remplacer(id, corps);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> supprimer(@PathVariable Long id) {
        service.supprimer(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/disponibilites")
    public List<Map<String, Object>> disponibilites(@PathVariable Long id,
                                                    @RequestParam(required = false) String debut,
                                                    @RequestParam(required = false) String fin) {
        return service.disponibilites(id, debut, fin);
    }
}
