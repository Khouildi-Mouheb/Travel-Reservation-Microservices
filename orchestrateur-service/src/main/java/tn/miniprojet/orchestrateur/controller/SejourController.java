package tn.miniprojet.orchestrateur.controller;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tn.miniprojet.orchestrateur.model.DemandeSejour;
import tn.miniprojet.orchestrateur.model.EtapeSejour;
import tn.miniprojet.orchestrateur.model.Sejour;
import tn.miniprojet.orchestrateur.model.Statut;
import tn.miniprojet.orchestrateur.repository.EtapeSejourRepository;
import tn.miniprojet.orchestrateur.repository.SejourRepository;
import tn.miniprojet.orchestrateur.service.Saga;

@RestController
@RequestMapping("/sejours")
public class SejourController {

    private final SejourRepository sejours;
    private final EtapeSejourRepository etapes;
    private final Saga saga;

    public SejourController(SejourRepository sejours, EtapeSejourRepository etapes, Saga saga) {
        this.sejours = sejours;
        this.etapes = etapes;
        this.saga = saga;
    }

    @PostMapping
    public ResponseEntity<Object> reserver(@RequestHeader("Idempotency-Key") String cle,
                                           @Valid @RequestBody DemandeSejour demande, Authentication client) {
        if (cle.isBlank() || cle.length() > 90) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Idempotency-Key : 1 à 90 caractères");
        }
        Optional<Sejour> existant = sejours.findByClientIdAndCleIdempotence(client.getName(), cle);
        if (existant.isPresent()) {
            return rejouer(existant.get(), demande);
        }
        Sejour sejour = new Sejour(client.getName(), cle, demande);
        try {
            sejour.version = sejours.saveAndFlush(sejour).version;
        } catch (DataIntegrityViolationException e) {
            // La même demande est arrivée deux fois en même temps
            return rejouer(sejours.findByClientIdAndCleIdempotence(client.getName(), cle).orElseThrow(() -> e), demande);
        }
        saga.reserver(sejour);
        return repondre(sejour, HttpStatus.CREATED);
    }

    @GetMapping
    public ResponseEntity<List<Sejour>> lister(@RequestParam(required = false) Statut statut,
                                               @RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "20") int size, Authentication client) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page >= 0 et size entre 1 et 100");
        }
        var statuts = statut == null ? List.of(Statut.values()) : List.of(statut);
        var resultat = sejours.chercher(estAdmin(client), client.getName(), statuts,
                PageRequest.of(page, size, Sort.by("creeA").descending()));
        return ResponseEntity.ok().header("X-Total-Count", "" + resultat.getTotalElements()).body(resultat.getContent());
    }

    @GetMapping("/{id}")
    public Sejour lire(@PathVariable UUID id, Authentication client) {
        Sejour sejour = sejours.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Séjour introuvable"));
        if (!estAdmin(client) && !sejour.clientId.equals(client.getName())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Ce séjour appartient à un autre client");
        }
        return sejour;
    }

    @GetMapping("/{id}/journal")
    public List<EtapeSejour> journal(@PathVariable UUID id, Authentication client) {
        return etapes.findBySejourIdOrderById(lire(id, client).id);
    }

    @PostMapping("/{id}/annulations")
    public ResponseEntity<Object> annuler(@PathVariable UUID id, Authentication client) {
        Sejour sejour = lire(id, client);
        if (sejour.statut == Statut.CONFIRME) {
            sejour.cause = Saga.ANNULATION_CLIENT;
            saga.annuler(sejour);
        } else if (!Saga.ANNULATION_CLIENT.equals(sejour.cause)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Seul un séjour CONFIRME peut être annulé (statut actuel : " + sejour.statut + ")");
        }
        return repondre(sejour, HttpStatus.OK);
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ProblemDetail dejaEnTraitement() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Ce séjour est déjà en cours de traitement");
    }

    private ResponseEntity<Object> rejouer(Sejour existant, DemandeSejour demande) {
        if (!existant.demande().equals(demande)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Clé déjà utilisée avec une autre demande");
        }
        return repondre(existant, HttpStatus.OK);
    }

    private ResponseEntity<Object> repondre(Sejour s, HttpStatus succes) {
        URI adresse = URI.create("/sejours/" + s.id);
        return switch (s.statut) {
            case CONFIRME, ANNULE -> ResponseEntity.status(succes).location(adresse).body(s);
            case ECHEC -> echec(s);
            default -> ResponseEntity.accepted().location(adresse).body(s);
        };
    }

    private ResponseEntity<Object> echec(Sejour s) {
        boolean panne = Saga.SERVICE_INDISPONIBLE.equals(s.cause);
        ProblemDetail probleme = ProblemDetail.forStatusAndDetail(
                panne ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.CONFLICT, s.detail);
        probleme.setTitle("Séjour en échec : " + s.cause);
        probleme.setProperty("cause", s.cause);
        probleme.setProperty("sejourId", s.id);
        var reponse = ResponseEntity.status(probleme.getStatus());
        if (panne) {
            reponse.header("Retry-After", "5");
        }
        return reponse.body(probleme);
    }

    private boolean estAdmin(Authentication client) {
        return client.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
