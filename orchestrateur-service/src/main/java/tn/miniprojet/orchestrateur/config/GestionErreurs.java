package tn.miniprojet.orchestrateur.config;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import java.net.URI;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import tn.miniprojet.orchestrateur.dto.ErreurChamp;
import tools.jackson.core.JacksonException;

/** Toutes les erreurs au format problem+json ; errors donne un élément par champ invalide. */
@RestControllerAdvice
public class GestionErreurs extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GestionErreurs.class);
    private static final String CHAMPS_INVALIDES = "La demande contient des champs invalides";

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e, HttpHeaders entetes,
                                                                  HttpStatusCode statut, WebRequest requete) {
        List<ErreurChamp> erreurs = e.getBindingResult().getFieldErrors().stream()
                .map(erreur -> new ErreurChamp(erreur.getField(), erreur.getDefaultMessage())).toList();
        return invalide(e, CHAMPS_INVALIDES, erreurs, entetes, requete);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Object> parametresInvalides(ConstraintViolationException e, WebRequest requete) {
        List<ErreurChamp> erreurs = e.getConstraintViolations().stream()
                .map(violation -> new ErreurChamp(nomDuParametre(violation), violation.getMessage())).toList();
        return invalide(e, CHAMPS_INVALIDES, erreurs, new HttpHeaders(), requete);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException e, HttpHeaders entetes,
                                                                  HttpStatusCode statut, WebRequest requete) {
        String champ = e.getCause() instanceof JacksonException json ? json.getPath().stream()
                .map(JacksonException.Reference::getPropertyName).filter(Objects::nonNull)
                .collect(Collectors.joining(".")) : "";
        if (champ.isEmpty()) {
            return invalide(e, "Le corps de la requête est absent ou n'est pas un JSON valide", List.of(), entetes, requete);
        }
        return invalide(e, CHAMPS_INVALIDES, List.of(new ErreurChamp(champ, "type ou format invalide")), entetes, requete);
    }

    @Override
    protected ResponseEntity<Object> handleTypeMismatch(TypeMismatchException e, HttpHeaders entetes,
                                                        HttpStatusCode statut, WebRequest requete) {
        String nom = e instanceof MethodArgumentTypeMismatchException argument ? argument.getName() : e.getPropertyName();
        return invalide(e, CHAMPS_INVALIDES, List.of(new ErreurChamp(nom, "type ou format invalide")), entetes, requete);
    }

    @Override
    protected ResponseEntity<Object> handleMissingServletRequestParameter(MissingServletRequestParameterException e,
                                                                          HttpHeaders entetes, HttpStatusCode statut,
                                                                          WebRequest requete) {
        return invalide(e, CHAMPS_INVALIDES, List.of(new ErreurChamp(e.getParameterName(), "paramètre obligatoire")),
                entetes, requete);
    }

    @Override
    protected ResponseEntity<Object> handleServletRequestBindingException(ServletRequestBindingException e, HttpHeaders entetes,
                                                                          HttpStatusCode statut, WebRequest requete) {
        if (e instanceof MissingRequestHeaderException entete) {
            return invalide(e, CHAMPS_INVALIDES, List.of(new ErreurChamp(entete.getHeaderName(), "en-tête obligatoire")),
                    entetes, requete);
        }
        return super.handleServletRequestBindingException(e, entetes, statut, requete);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception e, Object corps, HttpHeaders entetes,
                                                             HttpStatusCode statut, WebRequest requete) {
        ResponseEntity<Object> reponse = super.handleExceptionInternal(e, corps, entetes, statut, requete);
        if (reponse != null && reponse.getBody() instanceof ProblemDetail probleme) {
            ajouterInstance(probleme, requete);
        }
        return reponse;
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail erreurInattendue(Exception e, WebRequest requete) {
        log.error("Erreur inattendue", e);
        ProblemDetail probleme = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur interne du service");
        ajouterInstance(probleme, requete);
        return probleme;
    }

    private ResponseEntity<Object> invalide(Exception e, String detail, List<ErreurChamp> erreurs, HttpHeaders entetes,
                                            WebRequest requete) {
        ProblemDetail probleme = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
        if (!erreurs.isEmpty()) {
            probleme.setProperty("errors", erreurs.stream()
                    .sorted(Comparator.comparing(ErreurChamp::field).thenComparing(ErreurChamp::message)).toList());
        }
        return handleExceptionInternal(e, probleme, entetes, HttpStatus.BAD_REQUEST, requete);
    }

    private String nomDuParametre(ConstraintViolation<?> violation) {
        String chemin = violation.getPropertyPath().toString();
        String nom = chemin.substring(chemin.lastIndexOf('.') + 1);
        return nom.equals("cle") ? "Idempotency-Key" : nom;
    }

    private void ajouterInstance(ProblemDetail probleme, WebRequest requete) {
        if (probleme.getInstance() == null && requete instanceof ServletWebRequest servlet) {
            probleme.setInstance(URI.create(servlet.getRequest().getRequestURI()));
        }
    }
}
