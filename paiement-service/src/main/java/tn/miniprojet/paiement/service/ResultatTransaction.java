package tn.miniprojet.paiement.service;

import tn.miniprojet.paiement.model.TransactionPaiement;

public record ResultatTransaction(TransactionPaiement transaction, boolean creee) {
}
