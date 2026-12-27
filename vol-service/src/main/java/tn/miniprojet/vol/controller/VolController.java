package tn.miniprojet.vol.controller;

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
import tn.miniprojet.vol.model.Vol;
import tn.miniprojet.vol.service.VolService;

@RestController
@RequestMapping(value = "/vols", produces = MediaType.APPLICATION_JSON_VALUE)
public class VolController {

    private final VolService service;

    public VolController(VolService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Vol> creer(@RequestBody Map<String, Object> corps) {
        Vol vol = service.creer(corps);
        return ResponseEntity.created(URI.create("/vols/" + vol.getId())).body(vol);
    }

    @GetMapping
    public ResponseEntity<List<Vol>> lister(@RequestParam(required = false) String depart,
                                            @RequestParam(required = false) String arrivee,
                                            @RequestParam(required = false) String page,
                                            @RequestParam(required = false) String size) {
        Page<Vol> resultat = service.lister(depart, arrivee, page, size);
        return ResponseEntity.ok()
                .header("X-Total-Count", String.valueOf(resultat.getTotalElements()))
                .body(resultat.getContent());
    }

    @GetMapping("/{id}")
    public Vol lire(@PathVariable Long id) {
        return service.lire(id);
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Vol remplacer(@PathVariable Long id, @RequestBody Map<String, Object> corps) {
        return service.remplacer(id, corps);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> supprimer(@PathVariable Long id) {
        service.supprimer(id);
        return ResponseEntity.noContent().build();
    }
}
