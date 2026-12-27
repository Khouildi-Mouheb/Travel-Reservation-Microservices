CREATE TABLE IF NOT EXISTS chambre (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  type VARCHAR(30) NOT NULL,
  capacite INT NOT NULL,
  nombre_total INT NOT NULL,
  nombre_dispo INT NOT NULL,
  prix DECIMAL(13,3) NOT NULL,
  CONSTRAINT ck_chambre_dispo CHECK (nombre_dispo >= 0 AND nombre_dispo <= nombre_total)
);

CREATE TABLE IF NOT EXISTS reservation_hotel (
  id VARCHAR(36) PRIMARY KEY,
  chambre_id BIGINT NOT NULL,
  nombre INT NOT NULL,
  date_debut DATE NOT NULL,
  date_fin DATE NOT NULL,
  montant_total DECIMAL(13,3) NOT NULL,
  statut VARCHAR(20) NOT NULL,
  cle_idempotence VARCHAR(100),
  cree_a DATETIME(3) NOT NULL,
  maj_a DATETIME(3) NOT NULL,
  CONSTRAINT fk_reservation_chambre FOREIGN KEY (chambre_id) REFERENCES chambre(id)
);
