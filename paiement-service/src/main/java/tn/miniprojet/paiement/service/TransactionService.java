package tn.miniprojet.paiement.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tn.miniprojet.paiement.model.Constantes;
import tn.miniprojet.paiement.model.TransactionPaiement;
import tn.miniprojet.paiement.repository.CompteRepository;
import tn.miniprojet.paiement.repository.TransactionRepository;

@Service
public class TransactionService {

    private static final Logger log = LoggerFactory.getLogger(TransactionService.class);

    private final CompteRepository comptes;
    private final TransactionRepository transactions;
    private final Clock clock;
    private final TransactionTemplate transaction;
    private final BigDecimal montantMax;

    public TransactionService(CompteRepository comptes, TransactionRepository transactions, Clock clock,
                              PlatformTransactionManager gestionnaire,
                              @Value("${paiement.montant-max:1000000}") BigDecimal montantMax) {
        this.comptes = comptes;
        this.transactions = transactions;
        this.clock = clock;
        this.transaction = new TransactionTemplate(gestionnaire);
        this.montantMax = montantMax;
    }

    public ResultatTransaction operer(String numero, String type, String cle, Map<String, Object> corps) {
        verifierCle(cle);
        BigDecimal montant = Saisie.decimal(corps, "montant", montantMax, false);
        String empreinte = Empreinte.sha256(numero + ":" + type + ":" + montant.toPlainString());

        Optional<TransactionPaiement> existante = transactions.findByCleIdempotence(cle);
        if (existante.isPresent()) {
            return rejouer(existante.get(), empreinte);
        }
        try {
            return transaction.execute(statut -> executer(numero, type, montant, cle, empreinte));
        } catch (DataIntegrityViolationException e) {
            TransactionPaiement gagnante = transaction.execute(statut -> transactions.findByCleIdempotence(cle))
                    .orElseThrow(() -> e);
            return rejouer(gagnante, empreinte);
        }
    }

    @Transactional(readOnly = true)
    public TransactionPaiement lire(String id) {
        return transactions.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Transaction introuvable"));
    }

    @Transactional(readOnly = true)
    public Page<TransactionPaiement> lister(String compteNumero, String type, String statut, String cle,
                                            String page, String size) {
        String typeFiltre = type == null ? "" : type.trim();
        if (!typeFiltre.isEmpty() && !Constantes.TYPES.contains(typeFiltre)) {
            throw Saisie.erreur("Le paramètre 'type' doit valoir " + String.join(", ", Constantes.TYPES));
        }
        String statutFiltre = statut == null ? "" : statut.trim();
        if (!statutFiltre.isEmpty() && !Constantes.STATUTS.contains(statutFiltre)) {
            throw Saisie.erreur("Le paramètre 'statut' doit valoir " + String.join(", ", Constantes.STATUTS));
        }
        int numero = Saisie.parametre(page, "page", 0, 0, 1_000_000);
        int taille = Saisie.parametre(size, "size", 20, 1, 100);
        String compteFiltre = compteNumero == null ? "" : compteNumero.trim();
        String cleFiltre = cle == null ? "" : cle.trim();
        return transactions.chercher(compteFiltre, typeFiltre, statutFiltre, cleFiltre,
                PageRequest.of(numero, taille, Sort.by("creeA", "id")));
    }

    @Transactional
    public TransactionPaiement annuler(String id) {
        if (transactions.annuler(id, maintenant()) == 1) {
            TransactionPaiement annulee = lire(id);
            appliquerOperationInverse(annulee);
            BigDecimal solde = comptes.findById(annulee.getCompteNumero()).orElseThrow().getSolde();
            transactions.majSoldeApres(id, solde);
            log.info("Transaction {} annulée sur le compte {}", id, Masque.compte(annulee.getCompteNumero()));
            return lire(id);
        }
        TransactionPaiement existante = lire(id);
        if (Constantes.AJUSTEMENT.equals(existante.getType())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Un ajustement ne s'annule pas : fais un nouveau PUT");
        }
        if (Constantes.ANNULEE.equals(existante.getStatut())) {
            log.info("Annulation rejouée pour la transaction {}", id);
            return existante;
        }
        log.warn("Annulation refusée : la transaction {} est {}", id, existante.getStatut());
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Une transaction refusée ne peut pas être annulée");
    }

    private void appliquerOperationInverse(TransactionPaiement annulee) {
        if (Constantes.DEBIT.equals(annulee.getType())) {
            comptes.crediter(annulee.getCompteNumero(), annulee.getMontant());
            return;
        }
        if (comptes.debiter(annulee.getCompteNumero(), annulee.getMontant()) == 0) {
            log.warn("Annulation impossible : solde insuffisant pour annuler le crédit {}", annulee.getId());
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Solde insuffisant pour annuler ce crédit");
        }
    }

    private ResultatTransaction executer(String numero, String type, BigDecimal montant, String cle, String empreinte) {
        int lignes = Constantes.DEBIT.equals(type) ? comptes.debiter(numero, montant) : comptes.crediter(numero, montant);
        LocalDateTime maintenant = maintenant();
        TransactionPaiement nouvelle = new TransactionPaiement();
        nouvelle.setId(UUID.randomUUID().toString());
        nouvelle.setCompteNumero(numero);
        nouvelle.setType(type);
        nouvelle.setMontant(montant);
        nouvelle.setCleIdempotence(cle);
        nouvelle.setEmpreinte(empreinte);
        nouvelle.setCreeA(maintenant);
        nouvelle.setMajA(maintenant);
        if (lignes == 0) {
            if (!comptes.existsById(numero)) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Compte introuvable");
            }
            nouvelle.setStatut(Constantes.REFUSEE);
            log.warn("Débit refusé sur le compte {} : solde insuffisant", Masque.compte(numero));
        } else {
            nouvelle.setStatut(Constantes.REUSSIE);
            nouvelle.setSoldeApres(comptes.findById(numero).orElseThrow().getSolde());
            log.info("{} de {} réussi sur le compte {}", type, montant.toPlainString(), Masque.compte(numero));
        }
        return new ResultatTransaction(transactions.saveAndFlush(nouvelle), true);
    }

    private ResultatTransaction rejouer(TransactionPaiement existante, String empreinte) {
        if (!existante.getEmpreinte().equals(empreinte)) {
            log.warn("Clé d'idempotence réutilisée avec une autre demande");
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Clé déjà utilisée avec une autre demande");
        }
        log.info("Transaction {} rejouée avec la même clé", existante.getId());
        return new ResultatTransaction(existante, false);
    }

    private void verifierCle(String cle) {
        if (cle == null || cle.isBlank()) {
            throw Saisie.erreur("L'en-tête Idempotency-Key est obligatoire");
        }
        if (cle.length() > 100) {
            throw Saisie.erreur("L'en-tête Idempotency-Key ne doit pas dépasser 100 caractères");
        }
    }

    private LocalDateTime maintenant() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MILLIS);
    }
}
