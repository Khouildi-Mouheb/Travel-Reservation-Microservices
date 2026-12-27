package tn.miniprojet.orchestrateur.security;

public class JetonInvalideException extends RuntimeException {

    public JetonInvalideException(String message) {
        super(message);
    }
}
