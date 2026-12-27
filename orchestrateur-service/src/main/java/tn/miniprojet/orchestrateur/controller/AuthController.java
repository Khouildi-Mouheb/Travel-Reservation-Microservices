package tn.miniprojet.orchestrateur.controller;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.miniprojet.orchestrateur.security.AuthentificationService;
import tn.miniprojet.orchestrateur.security.TropDeTentativesException;

@RestController
@RequestMapping(value = "/auth", produces = MediaType.APPLICATION_JSON_VALUE)
public class AuthController {

    private final AuthentificationService service;

    public AuthController(AuthentificationService service) {
        this.service = service;
    }

    @PostMapping(value = "/token", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> token(@RequestBody Map<String, Object> corps, HttpServletRequest requete) {
        Map<String, Object> reponse = service.authentifier(corps, requete.getRemoteAddr());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("Pragma", "no-cache")
                .body(reponse);
    }

    @ExceptionHandler(TropDeTentativesException.class)
    public ResponseEntity<ProblemDetail> tropDeTentatives(TropDeTentativesException e, HttpServletRequest requete) {
        ProblemDetail probleme = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS,
                "Trop de tentatives de connexion, réessayer plus tard");
        probleme.setInstance(URI.create(requete.getRequestURI()));
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .header("Retry-After", String.valueOf(e.attenteSecondes()))
                .body(probleme);
    }
}
