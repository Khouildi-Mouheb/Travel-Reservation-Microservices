package tn.miniprojet.paiement.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
public class TransactionPaiement {

    private static final String FORMAT_DATE_HEURE = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'";

    @Id
    private String id;
    private String compteNumero;
    private String type;
    private BigDecimal montant;
    private String statut;
    private BigDecimal soldeApres;
    @JsonIgnore
    private String cleIdempotence;
    @JsonIgnore
    private String empreinte;
    @JsonFormat(pattern = FORMAT_DATE_HEURE)
    @Column(name = "cree_a")
    private LocalDateTime creeA;
    @JsonFormat(pattern = FORMAT_DATE_HEURE)
    @Column(name = "maj_a")
    private LocalDateTime majA;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getCompteNumero() {
        return compteNumero;
    }

    public void setCompteNumero(String compteNumero) {
        this.compteNumero = compteNumero;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public BigDecimal getMontant() {
        return montant;
    }

    public void setMontant(BigDecimal montant) {
        this.montant = montant;
    }

    public String getStatut() {
        return statut;
    }

    public void setStatut(String statut) {
        this.statut = statut;
    }

    public BigDecimal getSoldeApres() {
        return soldeApres;
    }

    public void setSoldeApres(BigDecimal soldeApres) {
        this.soldeApres = soldeApres;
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

    public LocalDateTime getMajA() {
        return majA;
    }

    public void setMajA(LocalDateTime majA) {
        this.majA = majA;
    }
}
