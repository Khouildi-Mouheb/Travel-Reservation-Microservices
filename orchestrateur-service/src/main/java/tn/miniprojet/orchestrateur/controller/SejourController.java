package tn.miniprojet.orchestrateur.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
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
import org.springframework.validation.annotation.Validated;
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
import tn.miniprojet.orchestrateur.dto.DemandeSejour;
import tn.miniprojet.orchestrateur.dto.EtapeReponse;
import tn.miniprojet.orchestrateur.dto.SejourReponse;
import tn.miniprojet.orchestrateur.model.Sejour;
import tn.miniprojet.orchestrateur.model.Statut;
import tn.miniprojet.orchestrateur.repository.EtapeSejourRepository;
import tn.miniprojet.orchestrateur.repository.SejourRepository;
import tn.miniprojet.orchestrateur.service.Saga;

@RestController
@Validated
@RequestMapping("/api/v1/sejours")
public class SejourController {

    private static final String MODIFIE = "La ressource a été modifiée";

    private final SejourRepository sejours;
    private final EtapeSejourRepository etapes;
    private final Saga saga;

    public SejourController(SejourRepository sejours, EtapeSejourRepository etapes, Saga saga) {
        this.sejours = sejours;
        this.etapes = etapes;
        this.saga = saga;
    }

    @PostMapping
    public ResponseEntity<Object> reserver(@RequestHeader("Idempotency-Key") @NotBlank @Size(max = 90) String cle,
                                           @Valid @RequestBody DemandeSejour demande, Authentication client) {
        if (!demande.dateFin().isAfter(demande.dateDebut())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "dateFin doit être après dateDebut");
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
    public ResponseEntity<List<SejourReponse>> lister(@RequestParam(required = false) Statut statut,
                                               @RequestParam(defaultValue = "0") @Min(0) int page,
                                               @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size, Authentication client) {
        var statuts = statut == null ? List.of(Statut.values()) : List.of(statut);
        var resultat = sejours.chercher(estAdmin(client), client.getName(), statuts,
                PageRequest.of(page, size, Sort.by("creeA").descending()));
        return ResponseEntity.ok().header("X-Total-Count", "" + resultat.getTotalElements()).body(resultat.map(SejourReponse::de).getContent());
    }

    @GetMapping("/{id}")
    public ResponseEntity<SejourReponse> lire(@PathVariable UUID id, Authentication client) {
        Sejour sejour = trouver(id, client);
        return ResponseEntity.ok().eTag(etag(sejour)).body(SejourReponse.de(sejour));
    }

    private Sejour trouver(UUID id, Authentication client) {
        Sejour sejour = sejours.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Séjour introuvable"));
        if (!estAdmin(client) && !sejour.clientId.equals(client.getName())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Ce séjour appartient à un autre client");
        }
        return sejour;
    }

    @GetMapping("/{id}/journal")
    public List<EtapeReponse> journal(@PathVariable UUID id, Authentication client) {
        return etapes.findBySejourIdOrderById(trouver(id, client).id).stream().map(EtapeReponse::de).toList();
    }

    @PostMapping("/{id}/annulations")
    public ResponseEntity<Object> annuler(@PathVariable UUID id,
                                          @RequestHeader(value = "If-Match", required = false) String ifMatch,
                                          Authentication client) {
        Sejour sejour = trouver(id, client);
        if (ifMatch != null && !ifMatch.equals("*") && !ifMatch.equals(etag(sejour))) {
            throw new ResponseStatusException(HttpStatus.PRECONDITION_FAILED, MODIFIE);
        }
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
    public ProblemDetail dejaEnTraitement(HttpServletRequest requete) {
        // La colonne version a changé entre la lecture et l'UPDATE : un autre traitement est passé avant
        if (requete.getHeader("If-Match") != null) {
            return ProblemDetail.forStatusAndDetail(HttpStatus.PRECONDITION_FAILED, MODIFIE);
        }
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Ce séjour est déjà en cours de traitement");
    }

    private ResponseEntity<Object> rejouer(Sejour existant, DemandeSejour demande) {
        if (!existant.demande().equals(demande)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Clé déjà utilisée avec une autre demande");
        }
        return repondre(existant, HttpStatus.OK);
    }

    private ResponseEntity<Object> repondre(Sejour s, HttpStatus succes) {
        URI adresse = URI.create("/api/v1/sejours/" + s.id);
        return switch (s.statut) {
            case CONFIRME, ANNULE -> ResponseEntity.status(succes).location(adresse).eTag(etag(s)).body(SejourReponse.de(s));
            case ECHEC -> echec(s);
            default -> ResponseEntity.accepted().location(adresse).eTag(etag(s)).body(SejourReponse.de(s));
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

    /** Empreinte de la version : change à chaque modification du séjour. */
    private String etag(Sejour s) {
        return "\"" + s.id + "-" + s.version + "\"";
    }

    private boolean estAdmin(Authentication client) {
        return client.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
