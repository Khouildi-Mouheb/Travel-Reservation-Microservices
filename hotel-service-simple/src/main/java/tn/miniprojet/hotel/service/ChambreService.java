package tn.miniprojet.hotel.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tn.miniprojet.hotel.dto.ChambreRequete;
import tn.miniprojet.hotel.model.Chambre;
import tn.miniprojet.hotel.repository.ChambreRepository;
import tn.miniprojet.hotel.repository.ReservationHotelRepository;

@Service
public class ChambreService {

    private static final Logger log = LoggerFactory.getLogger(ChambreService.class);

    private final ChambreRepository chambres;
    private final ReservationHotelRepository reservations;

    public ChambreService(ChambreRepository chambres, ReservationHotelRepository reservations) {
        this.chambres = chambres;
        this.reservations = reservations;
    }

    @Transactional
    public Chambre creer(ChambreRequete demande) {
        Chambre chambre = new Chambre();
        chambre.setType(demande.type());
        chambre.setCapacite(demande.capacite());
        chambre.setNombreTotal(demande.nombreTotal());
        chambre.setNombreDispo(chambre.getNombreTotal());
        chambre.setPrix(demande.prix().setScale(3));
        Chambre creee = chambres.save(chambre);
        log.info("Chambre {} créée", creee.getId());
        return creee;
    }

    @Transactional(readOnly = true)
    public Page<Chambre> lister(String type, int capaciteMin, int page, int size) {
                String typeFiltre = type == null ? "" : type.trim();
        return chambres.chercher(typeFiltre, capaciteMin, PageRequest.of(page, size, Sort.by("id")));
    }

    @Transactional(readOnly = true)
    public Chambre lire(Long id) {
        return chambres.findById(id).orElseThrow(() -> introuvable(id));
    }

    @Transactional
    public Chambre remplacer(Long id, ChambreRequete demande) {
        if (chambres.remplacer(id, demande.type(), demande.capacite(), demande.prix().setScale(3), demande.nombreTotal()) == 0) {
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
