package tn.miniprojet.orchestrateur.security;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.OptionalLong;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class LimiteurTentatives {

    private final Map<String, Deque<Instant>> echecs = new HashMap<>();
    private final int maximum;
    private final long fenetreSecondes;
    private final Clock clock;

    public LimiteurTentatives(@Value("${security.auth.max-failures:5}") int maximum,
                              @Value("${security.auth.window-seconds:60}") long fenetreSecondes,
                              Clock clock) {
        this.maximum = maximum;
        this.fenetreSecondes = fenetreSecondes;
        this.clock = clock;
    }

    public synchronized OptionalLong attenteRestante(String cle) {
        Deque<Instant> liste = purger(cle);
        if (liste.size() < maximum) {
            return OptionalLong.empty();
        }
        Instant liberation = liste.peekFirst().plusSeconds(fenetreSecondes);
        long secondes = Math.max(1, liberation.getEpochSecond() - clock.instant().getEpochSecond());
        return OptionalLong.of(secondes);
    }

    public synchronized void enregistrerEchec(String cle) {
        purger(cle).addLast(clock.instant());
    }

    public synchronized void reinitialiser(String cle) {
        echecs.remove(cle);
    }

    public synchronized void vider() {
        echecs.clear();
    }

    private Deque<Instant> purger(String cle) {
        Deque<Instant> liste = echecs.computeIfAbsent(cle, k -> new ArrayDeque<>());
        Instant limite = clock.instant().minusSeconds(fenetreSecondes);
        while (!liste.isEmpty() && !liste.peekFirst().isAfter(limite)) {
            liste.pollFirst();
        }
        return liste;
    }
}
