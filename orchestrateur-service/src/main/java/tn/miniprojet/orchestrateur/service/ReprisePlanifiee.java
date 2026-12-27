package tn.miniprojet.orchestrateur.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ReprisePlanifiee {

    private static final Logger log = LoggerFactory.getLogger(ReprisePlanifiee.class);

    private final RepriseService reprise;

    public ReprisePlanifiee(RepriseService reprise) {
        this.reprise = reprise;
    }

    @Scheduled(fixedDelayString = "${orchestrateur.reconciliation.interval-ms:30000}",
            initialDelayString = "${orchestrateur.reconciliation.interval-ms:30000}")
    public void reprendre() {
        try {
            int traites = reprise.reprendre();
            if (traites > 0) {
                log.info("{} séjour(s) repris", traites);
            }
        } catch (RuntimeException e) {
            log.error("Échec de la tâche de reprise", e);
        }
    }
}
