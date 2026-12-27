package tn.miniprojet.orchestrateur.client;

import java.util.concurrent.Semaphore;

public class Cloisonnement {

    private final Semaphore places;

    public Cloisonnement(int maxSimultanes) {
        this.places = new Semaphore(maxSimultanes);
    }

    public boolean essayerEntrer() {
        return places.tryAcquire();
    }

    public void sortir() {
        places.release();
    }
}
