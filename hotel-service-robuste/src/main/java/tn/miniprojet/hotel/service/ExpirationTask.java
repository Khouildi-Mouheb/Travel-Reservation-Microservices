package tn.miniprojet.hotel.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ExpirationTask {

    private static final Logger log = LoggerFactory.getLogger(ExpirationTask.class);

    private final ReservationService service;

    public ExpirationTask(ReservationService service) {
        this.service = service;
    }

    @Scheduled(fixedDelayString = "${hotel.expiry.interval-ms:30000}", initialDelayString = "${hotel.expiry.interval-ms:30000}")
    public void expirer() {
        try {
            int total = service.expirerLesReservations();
            if (total > 0) {
                log.info("{} réservation(s) expirée(s)", total);
            }
        } catch (RuntimeException e) {
            log.error("Échec de la tâche d'expiration", e);
        }
    }
}
