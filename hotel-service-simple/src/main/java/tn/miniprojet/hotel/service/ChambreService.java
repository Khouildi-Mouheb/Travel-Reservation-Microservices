package tn.miniprojet.hotel.service;

import java.math.BigDecimal;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tn.miniprojet.hotel.model.Chambre;
import tn.miniprojet.hotel.repository.ChambreRepository;
import tn.miniprojet.hotel.repository.ReservationHotelRepository;

@Service
public class ChambreService {

    private static final Logger log = LoggerFactory.getLogger(ChambreService.class);
    private static final BigDecimal PRIX_MAX = new BigDecimal("1000000");

    private final ChambreRepository chambres;
    private final ReservationHotelRepository reservations;

    public ChambreService(ChambreRepository chambres, ReservationHotelRepository reservations) {
        this.chambres = chambres;
        this.reservations = reservations;
    }

    @Transactional
    public Chambre creer(Map<String, Object> corps) {
        Chambre chambre = new Chambre();
        chambre.setType(Saisie.texte(corps, "type", 30));
        chambre.setCapacite(Saisie.entier(corps, "capacite", 1, 20));
        chambre.setNombreTotal(Saisie.entier(corps, "nombreTotal", 1, 1000));
        chambre.setNombreDispo(chambre.getNombreTotal());
        chambre.setPrix(Saisie.decimal(corps, "prix", PRIX_MAX));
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
        String type = Saisie.texte(corps, "type", 30);
        int capacite = Saisie.entier(corps, "capacite", 1, 20);
        int total = Saisie.entier(corps, "nombreTotal", 1, 1000);
        BigDecimal prix = Saisie.decimal(corps, "prix", PRIX_MAX);
        if (chambres.remplacer(id, type, capacite, prix, total) == 0) {
            lire(id);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Le nouveau nombre total est inférieur aux chambres déjà réservées");
        }
        log.info("Chambre {} remplacée", id);
        return lire(id);
    }

    @Transactional
    public void supprimer(Long id) {
        if (!chambres.existsById(id)) {
            throw introuvable(id);
        }
        if (reservations.existsByChambreId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La chambre a des réservations liées");
        }
        chambres.deleteById(id);
        log.info("Chambre {} supprimée", id);
    }

    private ResponseStatusException introuvable(Long id) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Chambre " + id + " introuvable");
    }
}
