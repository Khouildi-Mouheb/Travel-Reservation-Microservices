package tn.miniprojet.orchestrateur.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Un séjour et son avancement. Champs publics pour rester court. */
@Entity
public class Sejour {

    @Id
    public UUID id;
    /** Verrou optimiste : deux traitements simultanés du même séjour sont impossibles. */
    @Version
    @JsonIgnore
    public Long version;
    public String clientId;
    public String cleIdempotence;
    @Enumerated(EnumType.STRING)
    public Statut statut;
    public String cause;
    public String detail;

    public Long volId;
    public int nombrePlaces;
    public Long chambreId;
    public int nombreChambres;
    public LocalDate dateDebut;
    public LocalDate dateFin;
    public String compteNumero;

    public String resaVolId;
    public String resaHotelId;
    public String transactionId;
    public BigDecimal montantVol;
    public BigDecimal montantHotel;

    public Long dureeMs;
    @Column(name = "cree_a")
    public Instant creeA;
    @Column(name = "maj_a")
    public Instant majA;

    protected Sejour() {
    }

    public Sejour(String clientId, String cle, DemandeSejour d) {
        id = UUID.randomUUID();
        this.clientId = clientId;
        cleIdempotence = cle;
        statut = Statut.EN_COURS;
        volId = d.volId();
        nombrePlaces = d.nombrePlaces();
        chambreId = d.chambreId();
        nombreChambres = d.nombreChambres();
        dateDebut = d.dateDebut();
        dateFin = d.dateFin();
        compteNumero = d.compteNumero();
        creeA = Instant.now();
        majA = creeA;
    }

    public DemandeSejour demande() {
        return new DemandeSejour(volId, nombrePlaces, chambreId, nombreChambres, dateDebut, dateFin, compteNumero);
    }

    @JsonProperty
    public BigDecimal montantTotal() {
        return montantVol == null || montantHotel == null ? null : montantVol.add(montantHotel);
    }
}
