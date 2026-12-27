CREATE TABLE IF NOT EXISTS compte (
  numero VARCHAR(20) PRIMARY KEY,
  solde DECIMAL(13,3) NOT NULL,
  version INT NOT NULL,
  CONSTRAINT ck_compte_solde CHECK (solde >= 0)
);

CREATE TABLE IF NOT EXISTS transaction_paiement (
  id VARCHAR(36) PRIMARY KEY,
  compte_numero VARCHAR(20) NOT NULL,
  type VARCHAR(10) NOT NULL,
  montant DECIMAL(13,3) NOT NULL,
  statut VARCHAR(10) NOT NULL,
  solde_apres DECIMAL(13,3),
  cle_idempotence VARCHAR(100) NOT NULL UNIQUE,
  empreinte VARCHAR(64) NOT NULL,
  cree_a DATETIME(3) NOT NULL,
  maj_a DATETIME(3) NOT NULL,
  CONSTRAINT fk_transaction_compte FOREIGN KEY (compte_numero) REFERENCES compte(numero)
);

CREATE INDEX IF NOT EXISTS idx_transaction_compte ON transaction_paiement (compte_numero, cree_a);
