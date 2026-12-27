package tn.miniprojet.paiement.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import java.net.URI;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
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
import org.springframework.web.server.ResponseStatusException;
import tn.miniprojet.paiement.dto.MontantRequete;
import tn.miniprojet.paiement.dto.TransactionReponse;
import tn.miniprojet.paiement.model.Constantes;
import tn.miniprojet.paiement.model.TransactionPaiement;
import tn.miniprojet.paiement.service.ResultatTransaction;
import tn.miniprojet.paiement.service.TransactionService;

@RestController
@Validated
@RequestMapping(produces = MediaType.APPLICATION_JSON_VALUE)
public class TransactionController {

    private final TransactionService service;

    public TransactionController(TransactionService service) {
        this.service = service;
    }

    @PostMapping(value = "/api/v1/comptes/{numero}/debits", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<TransactionReponse> debiter(@PathVariable String numero,
                                                       @RequestHeader(value = "Idempotency-Key", required = false) String cle,
                                                       @Valid @RequestBody MontantRequete demande) {
        return repondre(service.operer(numero, Constantes.DEBIT, cle, demande));
    }

    @PostMapping(value = "/api/v1/comptes/{numero}/credits", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<TransactionReponse> crediter(@PathVariable String numero,
                                                        @RequestHeader(value = "Idempotency-Key", required = false) String cle,
                                                        @Valid @RequestBody MontantRequete demande) {
        return repondre(service.operer(numero, Constantes.CREDIT, cle, demande));
    }

    @GetMapping("/api/v1/transactions/{id}")
    public TransactionReponse lire(@PathVariable String id) {
        return TransactionReponse.de(service.lire(id));
    }

    @GetMapping("/api/v1/transactions")
    public ResponseEntity<List<TransactionReponse>> lister(@RequestParam(defaultValue = "") String compteNumero,
                                                            @RequestParam(defaultValue = "")
                                                            @Pattern(regexp = "|DEBIT|CREDIT|AJUSTEMENT", message = "doit valoir DEBIT, CREDIT, AJUSTEMENT")
                                                            String type,
                                                            @RequestParam(defaultValue = "")
                                                            @Pattern(regexp = "|REUSSIE|REFUSEE|ANNULEE", message = "doit valoir REUSSIE, REFUSEE, ANNULEE")
                                                            String statut,
                                                            @RequestParam(defaultValue = "") String cle,
                                                            @RequestParam(defaultValue = "0") @Min(0) @Max(1_000_000) int page,
                                                            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        Page<TransactionPaiement> resultat = service.lister(compteNumero, type, statut, cle, page, size);
        return ResponseEntity.ok()
                .header("X-Total-Count", String.valueOf(resultat.getTotalElements()))
                .body(resultat.map(TransactionReponse::de).getContent());
    }

    @PostMapping("/api/v1/transactions/{id}/annulations")
    public TransactionReponse annuler(@PathVariable String id) {
        return TransactionReponse.de(service.annuler(id));
    }

    private ResponseEntity<TransactionReponse> repondre(ResultatTransaction resultat) {
        TransactionPaiement transaction = resultat.transaction();
        if (Constantes.REFUSEE.equals(transaction.getStatut())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Solde insuffisant");
        }
        if (resultat.creee()) {
            return ResponseEntity.created(URI.create("/api/v1/transactions/" + transaction.getId())).body(TransactionReponse.de(transaction));
        }
        return ResponseEntity.ok(TransactionReponse.de(transaction));
    }
}
