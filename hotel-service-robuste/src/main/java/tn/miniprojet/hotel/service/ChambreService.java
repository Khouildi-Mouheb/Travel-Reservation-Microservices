package tn.miniprojet.hotel.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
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
import tn.miniprojet.hotel.repository.ChambreRepository;
import tn.miniprojet.hotel.repository.ReservationHotelRepository;

@Service
public class ChambreService {

    private static final Logger log = LoggerFactory.getLogger(ChambreService.class);
    private static final BigDecimal PRIX_MAX = new BigDecimal("1000000");

    private final ChambreRepository chambres;
    private final ReservationHotelRepository reservations;
    private final Clock clock;
    private final int nuitsMax;

    public ChambreService(ChambreRepository chambres, ReservationHotelRepository reservations, Clock clock,
                          @Value("${hotel.reservation.max-nights:30}") int nuitsMax) {
        this.chambres = chambres;
        this.reservations = reservations;
        this.clock = clock;
        this.nuitsMax = nuitsMax;
    }

    @Transactional
    public Chambre creer(Map<String, Object> corps) {
        Chambre chambre = new Chambre();
        remplir(chambre, corps);
        Chambre creee = chambres.save(chambre);
        log.info("Chambre {} créée", creee.getId());
        return creee;
    }

    @Transactional(readOnly = true)
    public Page<Chambre> lister(String type, String capaciteMin, String page, String size) {
        int numero = Saisie.parametre(page, "page", 0, 0, 1_000_000);
        int taille = Saisie.parametre(size, "size", 20, 1, 100);
        int minimum = Saisie.parametre(capaciteMin, "capaciteMin", 0, 0, 1000);
        String typeFiltre = type == null ? "" : type.trim();
        return chambres.chercher(typeFiltre, minimum, PageRequest.of(numero, taille, Sort.by("id")));
    }

    @Transactional(readOnly = true)
    public Chambre lire(Long id) {
        return chambres.findById(id).orElseThrow(() -> introuvable(id));
    }

    @Transactional
    public Chambre remplacer(Long id, Map<String, Object> corps) {
        Chambre chambre = chambres.verrouiller(id).orElseThrow(() -> introuvable(id));
        Chambre nouvelle = new Chambre();
        remplir(nouvelle, corps);
        verifierNouveauTotal(id, nouvelle.getNombreTotal());
        chambre.setType(nouvelle.getType());
        chambre.setCapacite(nouvelle.getCapacite());
        chambre.setNombreTotal(nouvelle.getNombreTotal());
        chambre.setPrix(nouvelle.getPrix());
        Chambre modifiee = chambres.save(chambre);
        log.info("Chambre {} remplacée", id);
        return modifiee;
    }

    @Transactional
    public void supprimer(Long id) {
        if (!chambres.existsById(id)) {
            throw introuvable(id);
        }
        if (reservations.existsByChambreId(id)) {
            log.warn("Suppression refusée : la chambre {} a des réservations", id);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La chambre a des réservations liées");
        }
        chambres.deleteById(id);
        log.info("Chambre {} supprimée", id);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> disponibilites(Long id, String debutTexte, String finTexte) {
        Chambre chambre = lire(id);
        LocalDate debut = Saisie.date(debutTexte, "debut");
        LocalDate fin = Saisie.date(finTexte, "fin");
        if (!fin.isAfter(debut)) {
            throw Saisie.erreur("La date 'fin' doit être après la date 'debut'");
        }
        if (ChronoUnit.DAYS.between(debut, fin) > nuitsMax) {
            throw Saisie.erreur("La période ne doit pas dépasser " + nuitsMax + " nuits");
        }
        LocalDateTime maintenant = LocalDateTime.now(clock);
        List<Map<String, Object>> resultat = new ArrayList<>();
        for (LocalDate nuit = debut; nuit.isBefore(fin); nuit = nuit.plusDays(1)) {
            long reservees = reservations.occupation(id, nuit, maintenant);
            Map<String, Object> ligne = new LinkedHashMap<>();
            ligne.put("nuit", nuit.toString());
            ligne.put("reservees", reservees);
            ligne.put("disponibles", chambre.getNombreTotal() - reservees);
            resultat.add(ligne);
        }
        return resultat;
    }

    private void verifierNouveauTotal(Long id, int nouveauTotal) {
        LocalDate aujourdhui = LocalDate.now(clock);
        LocalDateTime maintenant = LocalDateTime.now(clock);
        Map<LocalDate, Integer> occupationParNuit = new TreeMap<>();
        for (ReservationHotel reservation : reservations.actives(id, aujourdhui, maintenant)) {
            LocalDate premiere = reservation.getDateDebut().isBefore(aujourdhui) ? aujourdhui : reservation.getDateDebut();
            for (LocalDate nuit = premiere; nuit.isBefore(reservation.getDateFin()); nuit = nuit.plusDays(1)) {
                occupationParNuit.merge(nuit, reservation.getNombre(), Integer::sum);
            }
        }
        for (Map.Entry<LocalDate, Integer> nuit : occupationParNuit.entrySet()) {
            if (nuit.getValue() > nouveauTotal) {
                log.warn("Modification refusée : la nuit du {} a déjà {} réservation(s)", nuit.getKey(), nuit.getValue());
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Le nouveau nombre total est inférieur aux réservations de la nuit du " + nuit.getKey());
            }
        }
    }

    private void remplir(Chambre chambre, Map<String, Object> corps) {
        chambre.setType(Saisie.texte(corps, "type", 30));
        chambre.setCapacite(Saisie.entier(corps, "capacite", 1, 20));
        chambre.setNombreTotal(Saisie.entier(corps, "nombreTotal", 1, 1000));
        chambre.setPrix(Saisie.decimal(corps, "prix", PRIX_MAX));
    }

    private ResponseStatusException introuvable(Long id) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Chambre " + id + " introuvable");
    }
}
