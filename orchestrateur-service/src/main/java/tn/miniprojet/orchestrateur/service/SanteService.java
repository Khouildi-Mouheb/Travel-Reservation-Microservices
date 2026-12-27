package tn.miniprojet.orchestrateur.service;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import tn.miniprojet.orchestrateur.client.ClientHttp;
import tn.miniprojet.orchestrateur.client.ServiceDistant;

@Service
public class SanteService {

    private final ClientHttp client;

    public SanteService(ClientHttp client) {
        this.client = client;
    }

    public Map<String, Object> etat() {
        Map<String, Object> resultat = new LinkedHashMap<>();
        for (ServiceDistant service : ServiceDistant.values()) {
            Map<String, Object> ligne = new LinkedHashMap<>();
            ligne.put("joignable", client.sonder(service));
            ligne.put("disjoncteur", client.disjoncteur(service).etat().name());
            resultat.put(service.nom(), ligne);
        }
        return resultat;
    }
}
