package tn.miniprojet.orchestrateur.client;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Disjoncteur {

    private static final Logger log = LoggerFactory.getLogger(Disjoncteur.class);

    private final String nom;
    private final int seuilEchecs;
    private final Duration dureeOuverture;
    private final Clock clock;

    private EtatDisjoncteur etat = EtatDisjoncteur.CLOSED;
    private int echecsConsecutifs = 0;
    private Instant reouvertureA = Instant.EPOCH;
    private boolean essaiEnCours = false;

    public Disjoncteur(String nom, int seuilEchecs, Duration dureeOuverture, Clock clock) {
        this.nom = nom;
        this.seuilEchecs = seuilEchecs;
        this.dureeOuverture = dureeOuverture;
        this.clock = clock;
    }

    public synchronized boolean autoriserAppel() {
        if (etat == EtatDisjoncteur.CLOSED) {
            return true;
        }
        if (etat == EtatDisjoncteur.OPEN) {
            if (clock.instant().isBefore(reouvertureA)) {
                return false;
            }
            etat = EtatDisjoncteur.HALF_OPEN;
            essaiEnCours = true;
            log.info("Disjoncteur {} : HALF_OPEN, un appel d'essai est autorisé", nom);
            return true;
        }
        if (essaiEnCours) {
            return false;
        }
        essaiEnCours = true;
        return true;
    }

    public synchronized void enregistrerSucces() {
        if (etat != EtatDisjoncteur.CLOSED) {
            log.info("Disjoncteur {} : CLOSED", nom);
        }
        etat = EtatDisjoncteur.CLOSED;
        echecsConsecutifs = 0;
        essaiEnCours = false;
    }

    public synchronized void enregistrerEchec() {
        if (etat == EtatDisjoncteur.HALF_OPEN) {
            ouvrir();
            return;
        }
        echecsConsecutifs++;
        if (etat == EtatDisjoncteur.CLOSED && echecsConsecutifs >= seuilEchecs) {
            ouvrir();
        }
    }

    public synchronized EtatDisjoncteur etat() {
        if (etat == EtatDisjoncteur.OPEN && !clock.instant().isBefore(reouvertureA)) {
            return EtatDisjoncteur.HALF_OPEN;
        }
        return etat;
    }

    public synchronized void reinitialiser() {
        etat = EtatDisjoncteur.CLOSED;
        echecsConsecutifs = 0;
        essaiEnCours = false;
        reouvertureA = Instant.EPOCH;
    }

    private void ouvrir() {
        etat = EtatDisjoncteur.OPEN;
        essaiEnCours = false;
        reouvertureA = clock.instant().plus(dureeOuverture);
        log.warn("Disjoncteur {} : OPEN pendant {} s après {} échec(s)", nom, dureeOuverture.toSeconds(), echecsConsecutifs);
    }
}
