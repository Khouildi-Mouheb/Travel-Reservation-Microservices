package tn.miniprojet.orchestrateur.controller;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.miniprojet.orchestrateur.client.ServiceClient;
import tn.miniprojet.orchestrateur.client.ServiceDistant;

/** État des services et métriques calculées à partir des tables PostgreSQL. */
@RestController
public class SuiviController {

    private final ServiceClient client;
    private final JdbcTemplate sql;

    public SuiviController(ServiceClient client, JdbcTemplate sql) {
        this.client = client;
        this.sql = sql;
    }

    @GetMapping("/sante")
    public Map<String, Object> sante() {
        Map<String, Object> etat = new LinkedHashMap<>();
        for (ServiceDistant service : ServiceDistant.values()) {
            etat.put(service.name().toLowerCase(), Map.of(
                    "joignable", client.joignable(service),
                    "disjoncteur", client.disjoncteurOuvert(service) ? "OPEN" : "CLOSED"));
        }
        return etat;
    }

    @GetMapping("/metriques")
    public Map<String, List<Map<String, Object>>> metriques() {
        return Map.of(
                "sejours", sql.queryForList("""
                        SELECT statut AS "statut", cause AS "cause", COUNT(*) AS "nombre",
                               ROUND(AVG(duree_ms)) AS "dureeMoyenneMs"
                        FROM sejour GROUP BY statut, cause ORDER BY statut, cause"""),
                "etapes", sql.queryForList("""
                        SELECT etape AS "etape", COUNT(*) AS "appels",
                               COUNT(*) FILTER (WHERE resultat = 'OK') AS "succes",
                               COUNT(*) FILTER (WHERE resultat = 'REFUS') AS "refus",
                               COUNT(*) FILTER (WHERE resultat = 'INDISPONIBLE') AS "pannes",
                               SUM(tentatives) AS "tentatives",
                               ROUND(AVG(duree_ms)) AS "dureeMoyenneMs", MAX(duree_ms) AS "dureeMaxMs"
                        FROM etape_sejour GROUP BY etape ORDER BY etape"""));
    }
}
