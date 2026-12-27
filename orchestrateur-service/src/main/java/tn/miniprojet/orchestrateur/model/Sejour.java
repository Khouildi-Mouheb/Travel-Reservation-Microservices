package tn.miniprojet.orchestrateur.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
public class Sejour {

    private static final String FORMAT_DATE_HEURE = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'";

    @Id
    private String id;
    private String cleIdempotence;
    @JsonIgnore
    private String empreinte;
    private String clientId;
    private String statut;
    private String cause;
    private Long volId;
    private int nombrePlaces;
    private Long chambreId;
    private int nombreChambres;
    private LocalDate dateDebut;
    private LocalDate dateFin;
    private String compteNumero;
    private String resaVolId;
    private String resaHotelId;
    private String transactionId;
    private BigDecimal montantTotal;
    @JsonIgnore
    @Column(name = "verrou_jusqua", insertable = false, updatable = false)
    private LocalDateTime verrouJusqua;
    @Column(name = "tentatives_reprise", insertable = false, updatable = false)
    private int tentativesReprise;
    @Column(name = "cree_a")
    @JsonFormat(pattern = FORMAT_DATE_HEURE)
    private LocalDateTime creeA;
    @Column(name = "maj_a")
    @JsonFormat(pattern = FORMAT_DATE_HEURE)
    private LocalDateTime majA;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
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

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    public String getStatut() {
        return statut;
    }

    public void setStatut(String statut) {
        this.statut = statut;
    }

    public String getCause() {
        return cause;
    }

    public void setCause(String cause) {
        this.cause = cause;
    }

    public Long getVolId() {
        return volId;
    }

    public void setVolId(Long volId) {
        this.volId = volId;
    }

    public int getNombrePlaces() {
        return nombrePlaces;
    }

    public void setNombrePlaces(int nombrePlaces) {
        this.nombrePlaces = nombrePlaces;
    }

    public Long getChambreId() {
        return chambreId;
    }

    public void setChambreId(Long chambreId) {
        this.chambreId = chambreId;
    }

    public int getNombreChambres() {
        return nombreChambres;
    }

    public void setNombreChambres(int nombreChambres) {
        this.nombreChambres = nombreChambres;
    }

    public LocalDate getDateDebut() {
        return dateDebut;
    }

    public void setDateDebut(LocalDate dateDebut) {
        this.dateDebut = dateDebut;
    }

    public LocalDate getDateFin() {
        return dateFin;
    }

    public void setDateFin(LocalDate dateFin) {
        this.dateFin = dateFin;
    }

    public String getCompteNumero() {
        return compteNumero;
    }

    public void setCompteNumero(String compteNumero) {
        this.compteNumero = compteNumero;
    }

    public String getResaVolId() {
        return resaVolId;
    }

    public void setResaVolId(String resaVolId) {
        this.resaVolId = resaVolId;
    }

    public String getResaHotelId() {
        return resaHotelId;
    }

    public void setResaHotelId(String resaHotelId) {
        this.resaHotelId = resaHotelId;
    }

    public String getTransactionId() {
        return transactionId;
    }

    public void setTransactionId(String transactionId) {
        this.transactionId = transactionId;
    }

    public BigDecimal getMontantTotal() {
        return montantTotal;
    }

    public void setMontantTotal(BigDecimal montantTotal) {
        this.montantTotal = montantTotal;
    }

    public LocalDateTime getVerrouJusqua() {
        return verrouJusqua;
    }

    public int getTentativesReprise() {
        return tentativesReprise;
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
