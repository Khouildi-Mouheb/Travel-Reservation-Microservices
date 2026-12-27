package tn.miniprojet.paiement.controller;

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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.miniprojet.paiement.dto.CompteReponse;
import tn.miniprojet.paiement.dto.CompteRequete;
import tn.miniprojet.paiement.dto.SoldeRequete;
import tn.miniprojet.paiement.model.Compte;
import tn.miniprojet.paiement.service.CompteService;
import tn.miniprojet.paiement.service.Etag;

@RestController
@Validated
@RequestMapping(value = "/api/v1/comptes", produces = MediaType.APPLICATION_JSON_VALUE)
public class CompteController {

    private final CompteService service;

    public CompteController(CompteService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CompteReponse> creer(@Valid @RequestBody CompteRequete demande) {
        Compte compte = service.creer(demande);
        return ResponseEntity.created(URI.create("/api/v1/comptes/" + compte.getNumero()))
                .eTag(etag(compte)).body(CompteReponse.de(compte));
    }

    @GetMapping
    public ResponseEntity<List<CompteReponse>> lister(@RequestParam(defaultValue = "0") @Min(0) @Max(1_000_000) int page,
                                               @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        Page<Compte> resultat = service.lister(page, size);
        return ResponseEntity.ok()
                .header("X-Total-Count", String.valueOf(resultat.getTotalElements()))
                .body(resultat.map(CompteReponse::de).getContent());
    }

    @GetMapping("/{numero}")
    public ResponseEntity<CompteReponse> lire(@PathVariable String numero) {
        return repondre(service.lire(numero));
    }

    @PutMapping(value = "/{numero}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CompteReponse> remplacer(@PathVariable String numero,
            @RequestHeader(value = "If-Match", required = false) String ifMatch,
            @Valid @RequestBody SoldeRequete demande) {
        return repondre(service.remplacerSolde(numero, demande, ifMatch));
    }

    @DeleteMapping("/{numero}")
    public ResponseEntity<Void> supprimer(@PathVariable String numero) {
        service.supprimer(numero);
        return ResponseEntity.noContent().build();
    }

    private ResponseEntity<CompteReponse> repondre(Compte compte) {
        return ResponseEntity.ok().eTag(etag(compte)).body(CompteReponse.de(compte));
    }

    private String etag(Compte compte) {
        return Etag.de(compte.getNumero(), compte.getVersion());
    }
}
