package tn.miniprojet.paiement.controller;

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
import tn.miniprojet.paiement.model.Compte;
import tn.miniprojet.paiement.service.CompteService;

@RestController
@RequestMapping(value = "/comptes", produces = MediaType.APPLICATION_JSON_VALUE)
public class CompteController {

    private final CompteService service;

    public CompteController(CompteService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Compte> creer(@RequestBody Map<String, Object> corps) {
        Compte compte = service.creer(corps);
        return ResponseEntity.created(URI.create("/comptes/" + compte.getNumero())).body(compte);
    }

    @GetMapping
    public ResponseEntity<List<Compte>> lister(@RequestParam(required = false) String page,
                                               @RequestParam(required = false) String size) {
        Page<Compte> resultat = service.lister(page, size);
        return ResponseEntity.ok()
                .header("X-Total-Count", String.valueOf(resultat.getTotalElements()))
                .body(resultat.getContent());
    }

    @GetMapping("/{numero}")
    public Compte lire(@PathVariable String numero) {
        return service.lire(numero);
    }

    @PutMapping(value = "/{numero}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Compte remplacer(@PathVariable String numero, @RequestBody Map<String, Object> corps) {
        return service.remplacerSolde(numero, corps);
    }

    @DeleteMapping("/{numero}")
    public ResponseEntity<Void> supprimer(@PathVariable String numero) {
        service.supprimer(numero);
        return ResponseEntity.noContent().build();
    }
}
