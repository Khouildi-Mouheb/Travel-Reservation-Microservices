package tn.miniprojet.vol.service;

import java.math.BigDecimal;
import java.time.Clock;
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
import tn.miniprojet.vol.model.ReservationVol;
import tn.miniprojet.vol.model.Statut;
import tn.miniprojet.vol.model.Vol;
import tn.miniprojet.vol.repository.ReservationVolRepository;
import tn.miniprojet.vol.repository.VolRepository;

@Service
public class ReservationService {

    private static final Logger log = LoggerFactory.getLogger(ReservationService.class);

    private final VolRepository vols;
    private final ReservationVolRepository reservations;
    private final Clock clock;
    private final TransactionTemplate transaction;
    private final long ttlSecondes;
    private final int unitesMax;

    public ReservationService(VolRepository vols, ReservationVolRepository reservations, Clock clock,
                              PlatformTransactionManager gestionnaire,
                              @Value("${vol.reservation.ttl-seconds:600}") long ttlSecondes,
                              @Value("${vol.reservation.max-units:10}") int unitesMax) {
        this.vols = vols;
        this.reservations = reservations;
        this.clock = clock;
        this.transaction = new TransactionTemplate(gestionnaire);
        this.ttlSecondes = ttlSecondes;
        this.unitesMax = unitesMax;
    }

    public ResultatReservation reserver(String cle, Map<String, Object> corps) {
        verifierCle(cle);
        long volId = Saisie.entierLong(corps, "volId", 1, Long.MAX_VALUE);
        int nombre = Saisie.entier(corps, "nombre", 1, unitesMax);
        String empreinte = Empreinte.sha256(volId + ":" + nombre);

        Optional<ReservationVol> existante = reservations.findByCleIdempotence(cle);
        if (existante.isPresent()) {
            return rejouer(existante.get(), empreinte);
        }
        try {
            return transaction.execute(statut -> creer(cle, volId, nombre, empreinte));
        } catch (DataIntegrityViolationException e) {
            ReservationVol gagnante = transaction.execute(statut -> reservations.findByCleIdempotence(cle))
                    .orElseThrow(() -> e);
            return rejouer(gagnante, empreinte);
        }
    }

    @Transactional(readOnly = true)
    public ReservationVol lire(String id) {
        return reservations.findById(id).orElseThrow(() -> introuvable(id));
    }

    @Transactional(readOnly = true)
    public Page<ReservationVol> lister(String volId, String statut, String cle, String page, String size) {
        long vol = 0;
        if (volId != null && !volId.isBlank()) {
            try {
                vol = Long.parseLong(volId.trim());
            } catch (NumberFormatException e) {
                throw Saisie.erreur("Le paramètre 'volId' doit être un nombre entier");
            }
            if (vol < 1) {
                throw Saisie.erreur("Le paramètre 'volId' doit être positif");
            }
        }
        String statutFiltre = statut == null ? "" : statut.trim();
        if (!statutFiltre.isEmpty() && !Statut.TOUS.contains(statutFiltre)) {
            throw Saisie.erreur("Le paramètre 'statut' doit valoir " + String.join(", ", Statut.TOUS));
        }
        int numero = Saisie.parametre(page, "page", 0, 0, 1_000_000);
        int taille = Saisie.parametre(size, "size", 20, 1, 100);
        String cleFiltre = cle == null ? "" : cle.trim();
        return reservations.chercher(vol, statutFiltre, cleFiltre, PageRequest.of(numero, taille, Sort.by("creeA", "id")));
    }

    @Transactional
    public ReservationVol confirmer(String id) {
        if (reservations.confirmer(id, maintenant()) == 1) {
            log.info("Réservation {} confirmée", id);
            return lire(id);
        }
        ReservationVol reservation = lire(id);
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
    public ReservationVol annuler(String id) {
        if (reservations.annuler(id, maintenant()) == 1) {
            ReservationVol reservation = lire(id);
            vols.rendrePlaces(reservation.getVolId(), reservation.getNombre());
            log.info("Réservation {} annulée, {} place(s) rendue(s)", id, reservation.getNombre());
            return reservation;
        }
        ReservationVol reservation = lire(id);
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
            Boolean expiree = transaction.execute(statut -> expirerUne(id));
            if (Boolean.TRUE.equals(expiree)) {
                total++;
            }
        }
        return total;
    }

    private boolean expirerUne(String id) {
        if (reservations.expirer(id, maintenant()) != 1) {
            return false;
        }
        ReservationVol reservation = lire(id);
        vols.rendrePlaces(reservation.getVolId(), reservation.getNombre());
        log.info("Réservation {} expirée, {} place(s) rendue(s)", id, reservation.getNombre());
        return true;
    }

    private ResultatReservation creer(String cle, long volId, int nombre, String empreinte) {
        if (vols.retirerPlaces(volId, nombre) == 0) {
            if (!vols.existsById(volId)) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Vol " + volId + " introuvable");
            }
            log.warn("Réservation refusée : plus assez de places sur le vol {}", volId);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Plus assez de places disponibles");
        }
        Vol vol = vols.findById(volId).orElseThrow();
        LocalDateTime maintenant = maintenant();
        ReservationVol reservation = new ReservationVol();
        reservation.setId(UUID.randomUUID().toString());
        reservation.setVolId(volId);
        reservation.setNombre(nombre);
        reservation.setMontantTotal(vol.getPrix().multiply(BigDecimal.valueOf(nombre)).setScale(3));
        reservation.setStatut(Statut.EN_ATTENTE);
        reservation.setCleIdempotence(cle);
        reservation.setEmpreinte(empreinte);
        reservation.setCreeA(maintenant);
        reservation.setExpireA(maintenant.plusSeconds(ttlSecondes));
        reservation.setMajA(maintenant);
        ReservationVol enregistree = reservations.saveAndFlush(reservation);
        log.info("Réservation {} créée ({} place(s) sur le vol {})", enregistree.getId(), nombre, volId);
        return new ResultatReservation(enregistree, true);
    }

    private ResultatReservation rejouer(ReservationVol existante, String empreinte) {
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

    private LocalDateTime maintenant() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MILLIS);
    }

    private ResponseStatusException introuvable(String id) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Réservation " + id + " introuvable");
    }
}
