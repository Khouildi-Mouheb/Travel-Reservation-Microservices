package tn.miniprojet.orchestrateur.config;

import java.net.URI;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class GestionErreurs extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GestionErreurs.class);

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

    private void ajouterInstance(ProblemDetail probleme, WebRequest requete) {
        if (probleme.getInstance() == null && requete instanceof ServletWebRequest servlet) {
            probleme.setInstance(URI.create(servlet.getRequest().getRequestURI()));
        }
    }
}
