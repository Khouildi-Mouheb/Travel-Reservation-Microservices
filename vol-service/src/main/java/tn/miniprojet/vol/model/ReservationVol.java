package tn.miniprojet.vol.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
public class ReservationVol {

    private static final String FORMAT_DATE_HEURE = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'";

    @Id
    private String id;
    private Long volId;
    private int nombre;
    private BigDecimal montantTotal;
    private String statut;
    private int version = 1;
    @JsonIgnore
    private String cleIdempotence;
    @JsonIgnore
    private String empreinte;
    @JsonFormat(pattern = FORMAT_DATE_HEURE)
    @Column(name = "cree_a")
    private LocalDateTime creeA;
    @JsonFormat(pattern = FORMAT_DATE_HEURE)
    @Column(name = "expire_a")
    private LocalDateTime expireA;
    @JsonFormat(pattern = FORMAT_DATE_HEURE)
    @Column(name = "maj_a")
    private LocalDateTime majA;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public Long getVolId() {
        return volId;
    }

    public void setVolId(Long volId) {
        this.volId = volId;
    }

    public int getNombre() {
        return nombre;
    }

    public void setNombre(int nombre) {
        this.nombre = nombre;
    }

    public BigDecimal getMontantTotal() {
        return montantTotal;
    }

    public void setMontantTotal(BigDecimal montantTotal) {
        this.montantTotal = montantTotal;
    }

    public String getStatut() {
        return statut;
    }

    public void setStatut(String statut) {
        this.statut = statut;
    }

    public String getCleIdempotence() {
        return cleIdempotence;
    }

    public void setCleIdempotence(String cleIdempotence) {
        this.cleIdempotence = cleIdempotence;
    }

    public String getEmpreinte() {
        return empreinte;
    }

    public void setEmpreinte(String empreinte) {
        this.empreinte = empreinte;
    }

    public LocalDateTime getCreeA() {
        return creeA;
    }

    public void setCreeA(LocalDateTime creeA) {
        this.creeA = creeA;
    }

    public LocalDateTime getExpireA() {
        return expireA;
    }

    public void setExpireA(LocalDateTime expireA) {
        this.expireA = expireA;
    }

    public LocalDateTime getMajA() {
        return majA;
    }

    public void setMajA(LocalDateTime majA) {
        this.majA = majA;
    }

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }
}
