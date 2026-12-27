package tn.miniprojet.orchestrateur.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;
import java.util.UUID;

/** Une ligne par appel à un service : journal du séjour et mesures (durée, tentatives). */
@Entity
public class EtapeSejour {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    public UUID sejourId;
    public String etape;
    public String resultat;
    public Integer httpStatus;
    public String detail;
    public int tentatives;
    public long dureeMs;
    @Column(name = "cree_a")
    public Instant creeA = Instant.now();
}
