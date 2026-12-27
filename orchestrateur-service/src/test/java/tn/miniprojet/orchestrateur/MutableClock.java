package tn.miniprojet.orchestrateur;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

public class MutableClock extends Clock {

    private volatile Instant instant;

    public MutableClock(Instant depart) {
        this.instant = depart;
    }

    public void fixer(Instant nouveau) {
        this.instant = nouveau;
    }

    public void avancer(Duration duree) {
        this.instant = instant.plus(duree);
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return this;
    }

    @Override
    public Instant instant() {
        return instant;
    }
}
