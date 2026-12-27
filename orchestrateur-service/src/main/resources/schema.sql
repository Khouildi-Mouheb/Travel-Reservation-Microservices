CREATE TABLE IF NOT EXISTS sejour (
  id VARCHAR(36) PRIMARY KEY,
  cle_idempotence VARCHAR(100) NOT NULL UNIQUE,
  empreinte VARCHAR(64) NOT NULL,
  client_id VARCHAR(50) NOT NULL,
  statut VARCHAR(30) NOT NULL,
  cause VARCHAR(40),
  vol_id BIGINT NOT NULL,
  nombre_places INT NOT NULL,
  chambre_id BIGINT NOT NULL,
  nombre_chambres INT NOT NULL,
  date_debut DATE NOT NULL,
  date_fin DATE NOT NULL,
  compte_numero VARCHAR(20) NOT NULL,
  resa_vol_id VARCHAR(36),
  resa_hotel_id VARCHAR(36),
  transaction_id VARCHAR(36),
  montant_total DECIMAL(13,3),
  verrou_jusqua DATETIME(3),
  tentatives_reprise INT NOT NULL DEFAULT 0,
  cree_a DATETIME(3) NOT NULL,
  maj_a DATETIME(3) NOT NULL
);

CREATE TABLE IF NOT EXISTS etape_sejour (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  sejour_id VARCHAR(36) NOT NULL,
  etape VARCHAR(30) NOT NULL,
  resultat VARCHAR(20) NOT NULL,
  http_status INT,
  detail VARCHAR(255),
  tentatives INT NOT NULL,
  cree_a DATETIME(3) NOT NULL,
  CONSTRAINT fk_etape_sejour FOREIGN KEY (sejour_id) REFERENCES sejour(id)
);

CREATE INDEX IF NOT EXISTS idx_sejour_statut ON sejour (statut, maj_a);
CREATE INDEX IF NOT EXISTS idx_sejour_client ON sejour (client_id);
