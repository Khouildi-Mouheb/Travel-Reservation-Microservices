package tn.miniprojet.paiement.controller;

import java.net.URI;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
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
import org.springframework.web.server.ResponseStatusException;
import tn.miniprojet.paiement.model.Constantes;
import tn.miniprojet.paiement.model.TransactionPaiement;
import tn.miniprojet.paiement.service.ResultatTransaction;
import tn.miniprojet.paiement.service.TransactionService;

@RestController
@RequestMapping(produces = MediaType.APPLICATION_JSON_VALUE)
public class TransactionController {

    private final TransactionService service;

    public TransactionController(TransactionService service) {
        this.service = service;
    }

    @PostMapping(value = "/comptes/{numero}/debits", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<TransactionPaiement> debiter(@PathVariable String numero,
                                                       @RequestHeader(value = "Idempotency-Key", required = false) String cle,
                                                       @RequestBody Map<String, Object> corps) {
        return repondre(service.operer(numero, Constantes.DEBIT, cle, corps));
    }

    @PostMapping(value = "/comptes/{numero}/credits", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<TransactionPaiement> crediter(@PathVariable String numero,
                                                        @RequestHeader(value = "Idempotency-Key", required = false) String cle,
                                                        @RequestBody Map<String, Object> corps) {
        return repondre(service.operer(numero, Constantes.CREDIT, cle, corps));
    }

    @GetMapping("/transactions/{id}")
    public TransactionPaiement lire(@PathVariable String id) {
        return service.lire(id);
    }

    @GetMapping("/transactions")
    public ResponseEntity<List<TransactionPaiement>> lister(@RequestParam(required = false) String compteNumero,
                                                            @RequestParam(required = false) String type,
                                                            @RequestParam(required = false) String statut,
                                                            @RequestParam(required = false) String cle,
                                                            @RequestParam(required = false) String page,
                                                            @RequestParam(required = false) String size) {
        Page<TransactionPaiement> resultat = service.lister(compteNumero, type, statut, cle, page, size);
        return ResponseEntity.ok()
                .header("X-Total-Count", String.valueOf(resultat.getTotalElements()))
                .body(resultat.getContent());
    }

    @PostMapping("/transactions/{id}/annulations")
    public TransactionPaiement annuler(@PathVariable String id) {
        return service.annuler(id);
    }

    private ResponseEntity<TransactionPaiement> repondre(ResultatTransaction resultat) {
        TransactionPaiement transaction = resultat.transaction();
        if (Constantes.REFUSEE.equals(transaction.getStatut())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Solde insuffisant");
        }
        if (resultat.creee()) {
            return ResponseEntity.created(URI.create("/transactions/" + transaction.getId())).body(transaction);
        }
        return ResponseEntity.ok(transaction);
    }
}
