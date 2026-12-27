CREATE TABLE IF NOT EXISTS vol (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  numero_vol VARCHAR(10) NOT NULL,
  depart VARCHAR(50) NOT NULL,
  arrivee VARCHAR(50) NOT NULL,
  date_depart DATETIME(3) NOT NULL,
  nombre_total INT NOT NULL,
  nombre_dispo INT NOT NULL,
  prix DECIMAL(13,3) NOT NULL,
  CONSTRAINT ck_vol_dispo CHECK (nombre_dispo >= 0 AND nombre_dispo <= nombre_total)
);

CREATE TABLE IF NOT EXISTS reservation_vol (
  id VARCHAR(36) PRIMARY KEY,
  vol_id BIGINT NOT NULL,
  nombre INT NOT NULL,
  montant_total DECIMAL(13,3) NOT NULL,
  statut VARCHAR(20) NOT NULL,
  cle_idempotence VARCHAR(100) NOT NULL UNIQUE,
  empreinte VARCHAR(64) NOT NULL,
  version INT NOT NULL,
  cree_a DATETIME(3) NOT NULL,
  expire_a DATETIME(3) NOT NULL,
  maj_a DATETIME(3) NOT NULL,
  CONSTRAINT fk_reservation_vol_vol FOREIGN KEY (vol_id) REFERENCES vol(id)
);

CREATE INDEX IF NOT EXISTS idx_reservation_vol_statut_expire ON reservation_vol (statut, expire_a);
