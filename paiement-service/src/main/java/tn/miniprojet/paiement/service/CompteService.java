package tn.miniprojet.paiement.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tn.miniprojet.paiement.dto.CompteRequete;
import tn.miniprojet.paiement.dto.SoldeRequete;
import tn.miniprojet.paiement.model.Compte;
import tn.miniprojet.paiement.model.Constantes;
import tn.miniprojet.paiement.model.TransactionPaiement;
import tn.miniprojet.paiement.repository.CompteRepository;
import tn.miniprojet.paiement.repository.TransactionRepository;

@Service
public class CompteService {

    private static final Logger log = LoggerFactory.getLogger(CompteService.class);

    private final CompteRepository comptes;
    private final TransactionRepository transactions;
    private final Clock clock;

    public CompteService(CompteRepository comptes, TransactionRepository transactions, Clock clock) {
        this.comptes = comptes;
        this.transactions = transactions;
        this.clock = clock;
    }

    @Transactional
    public Compte creer(CompteRequete demande) {
        String numero = demande.numero();
        BigDecimal solde = demande.solde().setScale(3);
        if (comptes.existsById(numero)) {
            throw dejaExistant(numero);
        }
        try {
            comptes.inserer(numero, solde);
        } catch (DataIntegrityViolationException e) {
            throw dejaExistant(numero);
        }
        log.info("Compte {} créé", Masque.compte(numero));
        return lire(numero);
    }

    @Transactional(readOnly = true)
    public Page<Compte> lister(int page, int size) {
        return comptes.findAll(PageRequest.of(page, size, Sort.by("numero")));
    }

    @Transactional(readOnly = true)
    public Compte lire(String numero) {
        return comptes.findById(numero).orElseThrow(() -> introuvable(numero));
    }

    @Transactional
    public Compte remplacerSolde(String numero, SoldeRequete demande, String ifMatch) {
        int version = Etag.versionAttendue(ifMatch, numero);
        BigDecimal nouveau = demande.solde().setScale(3);
        Compte compte = comptes.verrouiller(numero).orElseThrow(() -> introuvable(numero));
        Etag.verifier(version, compte.getVersion());
        BigDecimal ancien = compte.getSolde();
        if (ancien.compareTo(nouveau) == 0) {
            log.info("Solde du compte {} inchangé", Masque.compte(numero));
            return compte;
        }
        if (comptes.remplacerSolde(numero, nouveau, version) == 0) {
            throw Etag.perimee();
        }
        BigDecimal difference = nouveau.subtract(ancien);
        LocalDateTime maintenant = LocalDateTime.now(clock).truncatedTo(ChronoUnit.MILLIS);
        TransactionPaiement ajustement = new TransactionPaiement();
        ajustement.setId(UUID.randomUUID().toString());
        ajustement.setCompteNumero(numero);
        ajustement.setType(Constantes.AJUSTEMENT);
        ajustement.setMontant(difference);
        ajustement.setStatut(Constantes.REUSSIE);
        ajustement.setSoldeApres(nouveau);
        ajustement.setCleIdempotence(UUID.randomUUID().toString());
        ajustement.setEmpreinte(Empreinte.sha256(numero + ":" + Constantes.AJUSTEMENT + ":" + difference.toPlainString()));
        ajustement.setCreeA(maintenant);
        ajustement.setMajA(maintenant);
        transactions.saveAndFlush(ajustement);
        log.info("Solde du compte {} ajusté de {}", Masque.compte(numero), difference.toPlainString());
        return lire(numero);
    }

    @Transactional
    public void supprimer(String numero) {
        if (!comptes.existsById(numero)) {
            throw introuvable(numero);
        }
        if (transactions.existsByCompteNumero(numero)) {
            log.warn("Suppression refusée : le compte {} a des transactions", Masque.compte(numero));
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Le compte a des transactions liées");
        }
        comptes.deleteById(numero);
        log.info("Compte {} supprimé", Masque.compte(numero));
    }

    private ResponseStatusException dejaExistant(String numero) {
        log.warn("Création refusée : le compte {} existe déjà", Masque.compte(numero));
        return new ResponseStatusException(HttpStatus.CONFLICT, "Un compte avec ce numéro existe déjà");
    }

    private ResponseStatusException introuvable(String numero) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Compte introuvable");
    }
}
