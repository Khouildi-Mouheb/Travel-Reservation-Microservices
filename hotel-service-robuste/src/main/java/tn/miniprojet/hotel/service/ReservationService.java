package tn.miniprojet.hotel.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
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
    private final TransactionTemplate transaction;
    private final long ttlSecondes;
    private final int unitesMax;
    private final int nuitsMax;

    public ReservationService(ChambreRepository chambres, ReservationHotelRepository reservations, Clock clock,
                              PlatformTransactionManager gestionnaire,
                              @Value("${hotel.reservation.ttl-seconds:600}") long ttlSecondes,
                              @Value("${hotel.reservation.max-units:10}") int unitesMax,
                              @Value("${hotel.reservation.max-nights:30}") int nuitsMax) {
        this.chambres = chambres;
        this.reservations = reservations;
        this.clock = clock;
        this.transaction = new TransactionTemplate(gestionnaire);
        this.ttlSecondes = ttlSecondes;
        this.unitesMax = unitesMax;
        this.nuitsMax = nuitsMax;
    }

    public ResultatReservation reserver(String cle, Map<String, Object> corps) {
        verifierCle(cle);
        long chambreId = Saisie.entierLong(corps, "chambreId", 1, Long.MAX_VALUE);
        int nombre = Saisie.entier(corps, "nombre", 1, unitesMax);
        LocalDate debut = Saisie.date(corps.get("dateDebut"), "dateDebut");
        LocalDate fin = Saisie.date(corps.get("dateFin"), "dateFin");
        verifierDates(debut, fin);
        String empreinte = Empreinte.sha256(chambreId + ":" + nombre + ":" + debut + ":" + fin);

        Optional<ReservationHotel> existante = reservations.findByCleIdempotence(cle);
        if (existante.isPresent()) {
            return rejouer(existante.get(), empreinte);
        }
        try {
            return transaction.execute(statut -> creer(cle, chambreId, nombre, debut, fin, empreinte));
        } catch (DataIntegrityViolationException e) {
            ReservationHotel gagnante = transaction.execute(statut -> reservations.findByCleIdempotence(cle))
                    .orElseThrow(() -> e);
            return rejouer(gagnante, empreinte);
        }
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
            if (chambre < 1) {
                throw Saisie.erreur("Le paramètre 'chambreId' doit être positif");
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
            log.info("Réservation {} confirmée", id);
            return lire(id);
        }
        ReservationHotel reservation = lire(id);
        if (Statut.CONFIRMEE.equals(reservation.getStatut())) {
            log.info("Confirmation rejouée pour la réservation {}", id);
            return reservation;
        }
        if (Statut.ANNULEE.equals(reservation.getStatut())) {
            log.warn("Confirmation refusée : la réservation {} est annulée", id);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Réservation annulée");
        }
        log.warn("Confirmation refusée : la réservation {} est expirée", id);
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Réservation expirée");
    }

    @Transactional
    public ReservationHotel annuler(String id) {
        if (reservations.annuler(id, maintenant()) == 1) {
            log.info("Réservation {} annulée", id);
            return lire(id);
        }
        ReservationHotel reservation = lire(id);
        if (Statut.ANNULEE.equals(reservation.getStatut())) {
            log.info("Annulation rejouée pour la réservation {}", id);
            return reservation;
        }
        log.warn("Annulation refusée : la réservation {} est expirée", id);
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Réservation expirée : elle ne peut plus être annulée");
    }

    public int expirerLesReservations() {
        List<String> identifiants = reservations.identifiantsExpires(maintenant());
        int total = 0;
        for (String id : identifiants) {
            Integer modifiees = transaction.execute(statut -> reservations.expirer(id, maintenant()));
            if (modifiees != null && modifiees == 1) {
                log.info("Réservation {} expirée", id);
                total++;
            }
        }
        return total;
    }

    private ResultatReservation creer(String cle, long chambreId, int nombre, LocalDate debut, LocalDate fin,
                                      String empreinte) {
        Chambre chambre = chambres.verrouiller(chambreId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Chambre " + chambreId + " introuvable"));
        Optional<ReservationHotel> existante = reservations.findByCleIdempotence(cle);
        if (existante.isPresent()) {
            return rejouer(existante.get(), empreinte);
        }
        LocalDateTime maintenant = maintenant();
        for (LocalDate nuit = debut; nuit.isBefore(fin); nuit = nuit.plusDays(1)) {
            long occupation = reservations.occupation(chambreId, nuit, maintenant);
            if (occupation + nombre > chambre.getNombreTotal()) {
                log.warn("Réservation refusée : chambre {} complète la nuit du {}", chambreId, nuit);
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Chambre complète la nuit du " + nuit);
            }
        }
        long nuits = ChronoUnit.DAYS.between(debut, fin);
        ReservationHotel reservation = new ReservationHotel();
        reservation.setId(UUID.randomUUID().toString());
        reservation.setChambreId(chambreId);
        reservation.setNombre(nombre);
        reservation.setMontantTotal(chambre.getPrix().multiply(BigDecimal.valueOf(nombre)).multiply(BigDecimal.valueOf(nuits)).setScale(3));
        reservation.setStatut(Statut.EN_ATTENTE);
        reservation.setCleIdempotence(cle);
        reservation.setEmpreinte(empreinte);
        reservation.setDateDebut(debut);
        reservation.setDateFin(fin);
        reservation.setCreeA(maintenant);
        reservation.setExpireA(maintenant.plusSeconds(ttlSecondes));
        reservation.setMajA(maintenant);
        ReservationHotel enregistree = reservations.saveAndFlush(reservation);
        log.info("Réservation {} créée (chambre {}, du {} au {})", enregistree.getId(), chambreId, debut, fin);
        return new ResultatReservation(enregistree, true);
    }

    private ResultatReservation rejouer(ReservationHotel existante, String empreinte) {
        if (!existante.getEmpreinte().equals(empreinte)) {
            log.warn("Clé d'idempotence réutilisée avec une autre demande");
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Clé déjà utilisée avec une autre demande");
        }
        log.info("Réservation {} rejouée avec la même clé", existante.getId());
        return new ResultatReservation(existante, false);
    }

    private void verifierCle(String cle) {
        if (cle == null || cle.isBlank()) {
            throw Saisie.erreur("L'en-tête Idempotency-Key est obligatoire");
        }
        if (cle.length() > 100) {
            throw Saisie.erreur("L'en-tête Idempotency-Key ne doit pas dépasser 100 caractères");
        }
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
