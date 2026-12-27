package tn.miniprojet.orchestrateur.controller;

import static tn.miniprojet.orchestrateur.model.Constantes.*;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.miniprojet.orchestrateur.model.EtapeSejour;
import tn.miniprojet.orchestrateur.model.Sejour;
import tn.miniprojet.orchestrateur.security.Identite;
import tn.miniprojet.orchestrateur.security.JwtFilter;
import tn.miniprojet.orchestrateur.service.ResultatSejour;
import tn.miniprojet.orchestrateur.service.SejourService;

@RestController
@RequestMapping(value = "/sejours", produces = MediaType.APPLICATION_JSON_VALUE)
public class SejourController {

    private final SejourService service;

    public SejourController(SejourService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Object> reserver(@RequestHeader(value = "Idempotency-Key", required = false) String cle,
                                           @RequestAttribute(JwtFilter.ATTRIBUT) Identite identite,
                                           @RequestBody Map<String, Object> corps, HttpServletRequest requete) {
        return repondre(service.reserver(cle, identite, corps), requete);
    }

    @GetMapping("/{id}")
    public Sejour lire(@PathVariable String id, @RequestAttribute(JwtFilter.ATTRIBUT) Identite identite) {
        return service.lire(id, identite);
    }

    @GetMapping
    public ResponseEntity<List<Sejour>> lister(@RequestAttribute(JwtFilter.ATTRIBUT) Identite identite,
                                               @RequestParam(required = false) String clientId,
                                               @RequestParam(required = false) String statut,
                                               @RequestParam(required = false) String page,
                                               @RequestParam(required = false) String size) {
        Page<Sejour> resultat = service.lister(identite, clientId, statut, page, size);
        return ResponseEntity.ok()
                .header("X-Total-Count", String.valueOf(resultat.getTotalElements()))
                .body(resultat.getContent());
    }

    @GetMapping("/{id}/journal")
    public List<EtapeSejour> journal(@PathVariable String id,
                                     @RequestAttribute(JwtFilter.ATTRIBUT) Identite identite) {
        return service.journal(id, identite);
    }

    @PostMapping("/{id}/annulations")
    public ResponseEntity<Object> annuler(@PathVariable String id,
                                          @RequestAttribute(JwtFilter.ATTRIBUT) Identite identite,
                                          HttpServletRequest requete) {
        return repondre(service.annuler(id, identite), requete);
    }

    private ResponseEntity<Object> repondre(ResultatSejour resultat, HttpServletRequest requete) {
        Sejour sejour = resultat.sejour();
        URI emplacement = URI.create("/sejours/" + sejour.getId());
        return switch (sejour.getStatut()) {
            case CONFIRME -> resultat.rejeu()
                    ? ResponseEntity.ok(sejour)
                    : ResponseEntity.created(emplacement).body(sejour);
            case ANNULE -> ResponseEntity.ok(sejour);
            case ECHEC -> probleme(sejour, requete);
            default -> ResponseEntity.accepted().location(emplacement).body(sejour);
        };
    }

    private ResponseEntity<Object> probleme(Sejour sejour, HttpServletRequest requete) {
        boolean indisponible = SERVICE_INDISPONIBLE.equals(sejour.getCause());
        HttpStatus statut = indisponible ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.CONFLICT;
        ProblemDetail probleme = ProblemDetail.forStatusAndDetail(statut, service.detailDeLEchec(sejour));
        probleme.setTitle("Séjour en échec : " + sejour.getCause());
        probleme.setInstance(URI.create(requete.getRequestURI()));
        probleme.setProperty("cause", sejour.getCause());
        probleme.setProperty("sejourId", sejour.getId());
        ResponseEntity.BodyBuilder reponse = ResponseEntity.status(statut).contentType(MediaType.APPLICATION_PROBLEM_JSON);
        if (indisponible) {
            reponse.header("Retry-After", "5");
        }
        return reponse.body(probleme);
    }
}
