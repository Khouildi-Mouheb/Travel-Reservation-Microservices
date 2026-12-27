package tn.miniprojet.orchestrateur.controller;

import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.miniprojet.orchestrateur.service.SanteService;

@RestController
public class SanteController {

    private final SanteService service;

    public SanteController(SanteService service) {
        this.service = service;
    }

    @GetMapping(value = "/sante", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> sante() {
        return service.etat();
    }
}
