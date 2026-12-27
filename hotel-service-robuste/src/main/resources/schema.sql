CREATE TABLE IF NOT EXISTS chambre (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  type VARCHAR(30) NOT NULL,
  capacite INT NOT NULL,
  nombre_total INT NOT NULL,
  prix DECIMAL(13,3) NOT NULL
);

CREATE TABLE IF NOT EXISTS reservation_hotel (
  id VARCHAR(36) PRIMARY KEY,
  chambre_id BIGINT NOT NULL,
  nombre INT NOT NULL,
  montant_total DECIMAL(13,3) NOT NULL,
  statut VARCHAR(20) NOT NULL,
  cle_idempotence VARCHAR(100) NOT NULL UNIQUE,
  empreinte VARCHAR(64) NOT NULL,
  version INT NOT NULL,
  date_debut DATE NOT NULL,
  date_fin DATE NOT NULL,
  cree_a DATETIME(3) NOT NULL,
  expire_a DATETIME(3) NOT NULL,
  maj_a DATETIME(3) NOT NULL,
  CONSTRAINT ck_reservation_hotel_dates CHECK (date_fin > date_debut),
  CONSTRAINT fk_reservation_hotel_chambre FOREIGN KEY (chambre_id) REFERENCES chambre(id)
);

CREATE INDEX IF NOT EXISTS idx_reservation_hotel_statut_expire ON reservation_hotel (statut, expire_a);
CREATE INDEX IF NOT EXISTS idx_reservation_hotel_dates ON reservation_hotel (chambre_id, date_debut, date_fin);
