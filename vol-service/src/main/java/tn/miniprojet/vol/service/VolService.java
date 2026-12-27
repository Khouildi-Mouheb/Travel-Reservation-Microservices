package tn.miniprojet.vol.service;

import java.time.ZoneOffset;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tn.miniprojet.vol.dto.VolRequete;
import tn.miniprojet.vol.model.Vol;
import tn.miniprojet.vol.repository.ReservationVolRepository;
import tn.miniprojet.vol.repository.VolRepository;

@Service
public class VolService {

    private static final Logger log = LoggerFactory.getLogger(VolService.class);

    private final VolRepository vols;
    private final ReservationVolRepository reservations;

    public VolService(VolRepository vols, ReservationVolRepository reservations) {
        this.vols = vols;
        this.reservations = reservations;
    }

    @Transactional
    public Vol creer(VolRequete demande) {
        Vol saisi = versEntite(demande);
        saisi.setNombreDispo(saisi.getNombreTotal());
        Vol cree = vols.save(saisi);
        log.info("Vol {} créé", cree.getId());
        return cree;
    }

    @Transactional(readOnly = true)
    public Page<Vol> lister(String depart, String arrivee, int page, int size) {
        String departFiltre = depart == null ? "" : depart.trim();
        String arriveeFiltre = arrivee == null ? "" : arrivee.trim();
        return vols.chercher(departFiltre, arriveeFiltre, PageRequest.of(page, size, Sort.by("id")));
    }

    @Transactional(readOnly = true)
    public Vol lire(Long id) {
        return vols.findById(id).orElseThrow(() -> introuvable(id));
    }

    @Transactional
    public Vol remplacer(Long id, VolRequete demande) {
        Vol saisi = versEntite(demande);
        int modifiees = vols.remplacer(id, saisi.getNumeroVol(), saisi.getDepart(), saisi.getArrivee(),
                saisi.getDateDepart(), saisi.getNombreTotal(), saisi.getPrix());
        if (modifiees == 0) {
            if (!vols.existsById(id)) {
                throw introuvable(id);
            }
            log.warn("Modification refusée : le vol {} a plus de places réservées que le nouveau total", id);
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Le nouveau nombre total est inférieur au nombre de places déjà réservées");
        }
        log.info("Vol {} remplacé", id);
        return lire(id);
    }

    @Transactional
    public void supprimer(Long id) {
        if (!vols.existsById(id)) {
            throw introuvable(id);
        }
        if (reservations.existsByVolId(id)) {
            log.warn("Suppression refusée : le vol {} a des réservations", id);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Le vol a des réservations liées");
        }
        vols.deleteById(id);
        log.info("Vol {} supprimé", id);
    }

    private Vol versEntite(VolRequete demande) {
        if (demande.depart().equalsIgnoreCase(demande.arrivee())) {
            throw Saisie.erreur("Les champs 'depart' et 'arrivee' doivent être différents");
        }
        Vol vol = new Vol();
        vol.setNumeroVol(demande.numeroVol());
        vol.setDepart(demande.depart());
        vol.setArrivee(demande.arrivee());
        vol.setDateDepart(demande.dateDepart().withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime());
        vol.setNombreTotal(demande.nombreTotal());
        vol.setPrix(demande.prix().setScale(3));
        return vol;
    }

    private ResponseStatusException introuvable(Long id) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Vol " + id + " introuvable");
    }
}
