package tn.miniprojet.orchestrateur.controller;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.miniprojet.orchestrateur.client.ServiceClient;
import tn.miniprojet.orchestrateur.client.ServiceDistant;
import tn.miniprojet.orchestrateur.dto.Metriques;
import tn.miniprojet.orchestrateur.dto.Metriques.MesureEtape;
import tn.miniprojet.orchestrateur.dto.Metriques.MesureSejour;
import tn.miniprojet.orchestrateur.dto.Sante;

/** État des services et métriques calculées à partir des tables PostgreSQL. */
@RestController
public class SuiviController {

    private final ServiceClient client;
    private final JdbcClient sql;

    public SuiviController(ServiceClient client, JdbcClient sql) {
        this.client = client;
        this.sql = sql;
    }

    @GetMapping("/sante")
    public Sante sante() {
        return new Sante(etat(ServiceDistant.VOL), etat(ServiceDistant.HOTEL), etat(ServiceDistant.PAIEMENT));
    }

    @GetMapping("/api/v1/metriques")
    public Metriques metriques() {
        return new Metriques(
                sql.sql("""
                        SELECT statut, cause, COUNT(*) AS nombre, ROUND(AVG(duree_ms)) AS duree_moyenne_ms
                        FROM sejour GROUP BY statut, cause ORDER BY statut, cause""")
                        .query(MesureSejour.class).list(),
                sql.sql("""
                        SELECT etape, COUNT(*) AS appels,
                               COUNT(*) FILTER (WHERE resultat = 'OK') AS succes,
                               COUNT(*) FILTER (WHERE resultat = 'REFUS') AS refus,
                               COUNT(*) FILTER (WHERE resultat = 'INDISPONIBLE') AS pannes,
                               SUM(tentatives) AS tentatives,
                               ROUND(AVG(duree_ms)) AS duree_moyenne_ms, MAX(duree_ms) AS duree_max_ms
                        FROM etape_sejour GROUP BY etape ORDER BY etape""")
                        .query(MesureEtape.class).list());
    }

    private Sante.Etat etat(ServiceDistant service) {
        return new Sante.Etat(client.joignable(service), client.disjoncteurOuvert(service) ? "OPEN" : "CLOSED");
    }
}
