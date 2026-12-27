package tn.miniprojet.orchestrateur.client;

import java.time.Duration;
import java.time.Instant;

/** Après 5 échecs de suite, bloque les appels pendant 20 s. Ensuite, un nouvel échec rebloque aussitôt. */
class Disjoncteur {

    private static final int SEUIL = 5;
    private static final Duration PAUSE = Duration.ofSeconds(20);

    private int echecs;
    private Instant ouvertJusqua = Instant.EPOCH;

    synchronized boolean ouvert() {
        return Instant.now().isBefore(ouvertJusqua);
    }

    synchronized void succes() {
        echecs = 0;
    }

    synchronized void echec() {
        if (++echecs >= SEUIL) {
            ouvertJusqua = Instant.now().plus(PAUSE);
        }
    }
}
