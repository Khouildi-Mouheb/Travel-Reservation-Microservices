package tn.miniprojet.hotel.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tn.miniprojet.hotel.model.Chambre;
import tn.miniprojet.hotel.model.ReservationHotel;
import tn.miniprojet.hotel.model.Statut;
import tn.miniprojet.hotel.repository.ChambreRepository;
import tn.miniprojet.hotel.repository.ReservationHotelRepository;

@Service
public class ReservationService {

    private static final Logger log = LoggerFactory.getLogger(ReservationService.class);

    private final ChambreRepository chambres;
    private final ReservationHotelRepository reservations;
    private final Clock clock;
    private final int unitesMax;
    private final int nuitsMax;

    public ReservationService(ChambreRepository chambres, ReservationHotelRepository reservations, Clock clock,
                              @Value("${hotel.reservation.max-units:10}") int unitesMax,
                              @Value("${hotel.reservation.max-nights:30}") int nuitsMax) {
        this.chambres = chambres;
        this.reservations = reservations;
        this.clock = clock;
        this.unitesMax = unitesMax;
        this.nuitsMax = nuitsMax;
    }

    @Transactional
    public ResultatReservation reserver(String cle, Map<String, Object> corps) {
        long chambreId = Saisie.entierLong(corps, "chambreId", 1, Long.MAX_VALUE);
        int nombre = Saisie.entier(corps, "nombre", 1, unitesMax);
        LocalDate debut = Saisie.date(corps.get("dateDebut"), "dateDebut");
        LocalDate fin = Saisie.date(corps.get("dateFin"), "dateFin");
        verifierDates(debut, fin);
        Chambre chambre = chambres.findById(chambreId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Chambre " + chambreId + " introuvable"));
        if (chambres.retirer(chambreId, nombre) == 0) {
            log.warn("Réservation refusée : plus assez de chambres pour {}", chambreId);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Plus assez de chambres disponibles");
        }
        long nuits = ChronoUnit.DAYS.between(debut, fin);
        LocalDateTime maintenant = maintenant();
        ReservationHotel reservation = new ReservationHotel();
        reservation.setId(UUID.randomUUID().toString());
        reservation.setChambreId(chambreId);
        reservation.setNombre(nombre);
        reservation.setMontantTotal(chambre.getPrix().multiply(BigDecimal.valueOf(nombre)).multiply(BigDecimal.valueOf(nuits)).setScale(3));
        reservation.setStatut(Statut.EN_ATTENTE);
        reservation.setCleIdempotence(cle == null || cle.isBlank() ? null : cle.trim());
        reservation.setDateDebut(debut);
        reservation.setDateFin(fin);
        reservation.setCreeA(maintenant);
        reservation.setMajA(maintenant);
        ReservationHotel enregistree = reservations.saveAndFlush(reservation);
        log.info("Réservation {} créée (chambre {}, du {} au {})", enregistree.getId(), chambreId, debut, fin);
        return new ResultatReservation(enregistree, true);
    }

    @Transactional(readOnly = true)
    public ReservationHotel lire(String id) {
        return reservations.findById(id).orElseThrow(() -> introuvable(id));
    }

    @Transactional(readOnly = true)
    public Page<ReservationHotel> lister(String chambreId, String statut, String cle, String page, String size) {
        long chambre = 0;
        if (chambreId != null && !chambreId.isBlank()) {
            try {
                chambre = Long.parseLong(chambreId.trim());
            } catch (NumberFormatException e) {
                throw Saisie.erreur("Le paramètre 'chambreId' doit être un nombre entier");
            }
        }
        String statutFiltre = statut == null ? "" : statut.trim();
        if (!statutFiltre.isEmpty() && !Statut.TOUS.contains(statutFiltre)) {
            throw Saisie.erreur("Le paramètre 'statut' doit valoir " + String.join(", ", Statut.TOUS));
        }
        int numero = Saisie.parametre(page, "page", 0, 0, 1_000_000);
        int taille = Saisie.parametre(size, "size", 20, 1, 100);
        String cleFiltre = cle == null ? "" : cle.trim();
        return reservations.chercher(chambre, statutFiltre, cleFiltre, PageRequest.of(numero, taille, Sort.by("creeA", "id")));
    }

    @Transactional
    public ReservationHotel confirmer(String id) {
        if (reservations.confirmer(id, maintenant()) == 1) {
            return lire(id);
        }
        ReservationHotel reservation = lire(id);
        if (Statut.CONFIRMEE.equals(reservation.getStatut())) {
            return reservation;
        }
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Réservation annulée");
    }

    @Transactional
    public ReservationHotel annuler(String id) {
        ReservationHotel reservation = lire(id);
        if (reservations.annuler(id, maintenant()) == 1) {
            chambres.rendre(reservation.getChambreId(), reservation.getNombre());
            log.info("Réservation {} annulée", id);
            return lire(id);
        }
        return reservation;
    }

    private void verifierDates(LocalDate debut, LocalDate fin) {
        if (debut.isBefore(LocalDate.now(clock))) {
            throw Saisie.erreur("La date 'dateDebut' ne peut pas être dans le passé");
        }
        if (!fin.isAfter(debut)) {
            throw Saisie.erreur("La date 'dateFin' doit être après 'dateDebut'");
        }
        if (ChronoUnit.DAYS.between(debut, fin) > nuitsMax) {
            throw Saisie.erreur("Le séjour ne doit pas dépasser " + nuitsMax + " nuits");
        }
    }

    private LocalDateTime maintenant() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MILLIS);
    }

    private ResponseStatusException introuvable(String id) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Réservation " + id + " introuvable");
    }
}
