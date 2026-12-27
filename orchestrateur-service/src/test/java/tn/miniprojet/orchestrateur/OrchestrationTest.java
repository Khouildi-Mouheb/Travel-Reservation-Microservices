package tn.miniprojet.orchestrateur;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.ExpectedCount.manyTimes;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseActions;
import org.springframework.test.web.client.match.MockRestRequestMatchers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tn.miniprojet.orchestrateur.client.ClientHttp;
import tn.miniprojet.orchestrateur.client.ServiceDistant;
import tn.miniprojet.orchestrateur.model.EtapeSejour;
import tn.miniprojet.orchestrateur.model.Sejour;
import tn.miniprojet.orchestrateur.repository.EtapeSejourRepository;
import tn.miniprojet.orchestrateur.repository.SejourRepository;
import tn.miniprojet.orchestrateur.security.JetonService;
import tn.miniprojet.orchestrateur.service.RepriseService;

@SpringBootTest(properties = {
        "orchestrateur.vol.url=http://vol.test",
        "orchestrateur.hotel.url=http://hotel.test",
        "orchestrateur.paiement.url=http://paiement.test",
        "orchestrateur.reconciliation.interval-ms=3600000"})
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import(ConfigDeTest.class)
class OrchestrationTest {

    private static final String CLE_API = "dev-key-change-me";
    private static final String VOL = "http://vol.test";
    private static final String HOTEL = "http://hotel.test";
    private static final String PAIEMENT = "http://paiement.test";
    private static final String DEMANDE = "{\"volId\":1,\"nombrePlaces\":2,\"chambreId\":5,\"nombreChambres\":1,"
            + "\"dateDebut\":\"2027-07-14\",\"dateFin\":\"2027-07-16\",\"compteNumero\":\"C-001\"}";

    @Autowired
    MockMvc mvc;
    @Autowired
    MockRestServiceServer serveur;
    @Autowired
    SejourRepository sejours;
    @Autowired
    EtapeSejourRepository etapes;
    @Autowired
    ClientHttp client;
    @Autowired
    MutableClock horloge;
    @Autowired
    ConfigDeTest.PausesEnregistrees pauses;
    @Autowired
    RepriseService reprise;
    @Autowired
    JetonService jetons;

    private String jeton(String sujet) {
        return "Bearer " + jetons.emettre(sujet, Set.of("CLIENT"));
    }

    private String jetonAdmin() {
        return "Bearer " + jetons.emettre("admin-test", Set.of("ADMIN"));
    }

    @BeforeEach
    void preparer() {
        serveur.reset();
        etapes.deleteAll();
        sejours.deleteAll();
        horloge.fixer(ConfigDeTest.DEPART);
        pauses.vider();
        for (ServiceDistant service : ServiceDistant.values()) {
            client.disjoncteur(service).reinitialiser();
        }
    }

    private ResultActions reserver(String cle, String clientId, String corps) throws Exception {
        return mvc.perform(post("/sejours").header("Authorization", jeton(clientId)).header("Idempotency-Key", cle)
                .contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    private ResultActions lire(String chemin, String clientId) throws Exception {
        return mvc.perform(get(chemin).header("Authorization", jeton(clientId)));
    }

    private ResultActions annuler(String id, String clientId) throws Exception {
        return mvc.perform(post("/sejours/" + id + "/annulations").header("Authorization", jeton(clientId)));
    }

    private ResponseActions attendre(HttpMethod methode, String url, String cleIdempotence) {
        ResponseActions attente = serveur.expect(requestTo(url)).andExpect(method(methode))
                .andExpect(header("X-API-Key", CLE_API));
        if (cleIdempotence != null) {
            attente.andExpect(header("Idempotency-Key", cleIdempotence));
        }
        return attente;
    }

    private void repondre(HttpMethod methode, String url, String cleIdempotence, HttpStatus statut, String corps) {
        MediaType type = statut.value() >= 400 ? MediaType.APPLICATION_PROBLEM_JSON : MediaType.APPLICATION_JSON;
        attendre(methode, url, cleIdempotence).andRespond(withStatus(statut).contentType(type).body(corps));
    }

    private void volVerifie(String dateDepart) {
        repondre(HttpMethod.GET, VOL + "/vols/1", null, HttpStatus.OK,
                "{\"id\":1,\"dateDepart\":\"" + dateDepart + "\",\"nombreDispo\":9}");
    }

    private void volReserve(String cle) {
        attendre(HttpMethod.POST, VOL + "/reservations", cle + "-vol")
                .andExpect(MockRestRequestMatchers.jsonPath("$.volId").value(1)).andExpect(MockRestRequestMatchers.jsonPath("$.nombre").value(2))
                .andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"id\":\"rv-1\",\"montantTotal\":501.000,\"statut\":\"EN_ATTENTE\"}"));
    }

    private void hotelReserve(String cle) {
        attendre(HttpMethod.POST, HOTEL + "/reservations", cle + "-hotel")
                .andExpect(MockRestRequestMatchers.jsonPath("$.chambreId").value(5)).andExpect(MockRestRequestMatchers.jsonPath("$.nombre").value(1))
                .andExpect(MockRestRequestMatchers.jsonPath("$.dateDebut").value("2027-07-14")).andExpect(MockRestRequestMatchers.jsonPath("$.dateFin").value("2027-07-16"))
                .andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"id\":\"rh-1\",\"montantTotal\":400.000,\"statut\":\"EN_ATTENTE\"}"));
    }

    private void debitReussi(String cle) {
        attendre(HttpMethod.POST, PAIEMENT + "/comptes/C-001/debits", cle + "-paiement")
                .andExpect(MockRestRequestMatchers.jsonPath("$.montant").value(901.0))
                .andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"id\":\"tx-1\",\"statut\":\"REUSSIE\"}"));
    }

    private void debutNominal(String cle) {
        volVerifie("2027-07-14T08:30:00.000Z");
        volReserve(cle);
        hotelReserve(cle);
    }

    private void confirmationsReussies() {
        repondre(HttpMethod.POST, VOL + "/reservations/rv-1/confirmations", null, HttpStatus.OK, "{\"statut\":\"CONFIRMEE\"}");
        repondre(HttpMethod.POST, HOTEL + "/reservations/rh-1/confirmations", null, HttpStatus.OK, "{\"statut\":\"CONFIRMEE\"}");
    }

    private void annulationsReussies(boolean paiement) {
        if (paiement) {
            repondre(HttpMethod.POST, PAIEMENT + "/transactions/tx-1/annulations", null, HttpStatus.OK, "{\"statut\":\"ANNULEE\"}");
        }
        repondre(HttpMethod.POST, HOTEL + "/reservations/rh-1/annulations", null, HttpStatus.OK, "{\"statut\":\"ANNULEE\"}");
        repondre(HttpMethod.POST, VOL + "/reservations/rv-1/annulations", null, HttpStatus.OK, "{\"statut\":\"ANNULEE\"}");
    }

    private void sejourConfirme(String cle) throws Exception {
        debutNominal(cle);
        debitReussi(cle);
        confirmationsReussies();
        reserver(cle, "alice", DEMANDE).andExpect(status().isCreated());
    }

    private Sejour sejour(String cle) {
        return sejours.findByCleIdempotence(cle).orElseThrow();
    }

    private List<String> etapesDuJournal(String cle) {
        return etapes.findBySejourIdOrderByIdAsc(sejour(cle).getId()).stream()
                .map(e -> e.getEtape() + ":" + e.getResultat()).toList();
    }

    @Test
    void casNominalConfirmeLeSejour() throws Exception {
        debutNominal("nominal");
        debitReussi("nominal");
        confirmationsReussies();
        reserver("nominal", "alice", DEMANDE)
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.statut").value("CONFIRME"))
                .andExpect(jsonPath("$.montantTotal").value(901.0))
                .andExpect(jsonPath("$.clientId").value("alice"))
                .andExpect(jsonPath("$.cleIdempotence").value("nominal"))
                .andExpect(jsonPath("$.resaVolId").value("rv-1"))
                .andExpect(jsonPath("$.resaHotelId").value("rh-1"))
                .andExpect(jsonPath("$.transactionId").value("tx-1"));
        serveur.verify();
        assertEquals(List.of("VOL_VERIFIER:OK", "VOL_RESERVER:OK", "HOTEL_RESERVER:OK", "PAIEMENT_DEBITER:OK",
                "VOL_CONFIRMER:OK", "HOTEL_CONFIRMER:OK"), etapesDuJournal("nominal"));
        assertEquals(0, new java.math.BigDecimal("901").compareTo(sejour("nominal").getMontantTotal()));
    }

    @Test
    void volCompletDonneEchecSansToucherHotelNiPaiement() throws Exception {
        volVerifie("2027-07-14T08:30:00.000Z");
        repondre(HttpMethod.POST, VOL + "/reservations", "vol-complet-vol", HttpStatus.CONFLICT,
                "{\"status\":409,\"detail\":\"Plus assez de places disponibles\"}");
        reserver("vol-complet", "alice", DEMANDE)
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.cause").value("VOL_COMPLET"))
                .andExpect(jsonPath("$.detail").value("Plus assez de places disponibles"))
                .andExpect(jsonPath("$.instance").value("/sejours"));
        serveur.verify();
        assertEquals("ECHEC", sejour("vol-complet").getStatut());
    }

    @Test
    void chambreCompletePourUneNuitAnnuleLeVol() throws Exception {
        volVerifie("2027-07-14T08:30:00.000Z");
        volReserve("chambre-pleine");
        repondre(HttpMethod.POST, HOTEL + "/reservations", "chambre-pleine-hotel", HttpStatus.CONFLICT,
                "{\"status\":409,\"detail\":\"Chambre complète la nuit du 2027-07-14\"}");
        repondre(HttpMethod.POST, VOL + "/reservations/rv-1/annulations", null, HttpStatus.OK, "{\"statut\":\"ANNULEE\"}");
        reserver("chambre-pleine", "alice", DEMANDE)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.cause").value("CHAMBRE_COMPLETE"))
                .andExpect(jsonPath("$.detail").value("Chambre complète la nuit du 2027-07-14"));
        serveur.verify();
        assertEquals(List.of("VOL_VERIFIER:OK", "VOL_RESERVER:OK", "HOTEL_RESERVER:REFUS", "VOL_ANNULER:OK"),
                etapesDuJournal("chambre-pleine"));
    }

    @Test
    void dateDeDepartDifferenteDonneDatesIncoherentesSansReservation() throws Exception {
        volVerifie("2027-07-15T08:30:00.000Z");
        reserver("dates", "alice", DEMANDE)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.cause").value("DATES_INCOHERENTES"));
        serveur.verify();
        assertEquals(null, sejour("dates").getResaVolId());
    }

    @Test
    void volIntrouvableDonneRessourceIntrouvable() throws Exception {
        repondre(HttpMethod.GET, VOL + "/vols/1", null, HttpStatus.NOT_FOUND, "{\"status\":404,\"detail\":\"Vol 1 introuvable\"}");
        reserver("vol-inconnu", "alice", DEMANDE)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.cause").value("RESSOURCE_INTROUVABLE"))
                .andExpect(jsonPath("$.detail").value("Vol 1 introuvable"));
        serveur.verify();
    }

    @Test
    void soldeInsuffisantAnnuleVolEtHotel() throws Exception {
        debutNominal("solde");
        repondre(HttpMethod.POST, PAIEMENT + "/comptes/C-001/debits", "solde-paiement", HttpStatus.CONFLICT,
                "{\"status\":409,\"detail\":\"Solde insuffisant\"}");
        annulationsReussies(false);
        reserver("solde", "alice", DEMANDE)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.cause").value("SOLDE_INSUFFISANT"));
        serveur.verify();
        assertEquals("ECHEC", sejour("solde").getStatut());
    }

    @Test
    void confirmationDeLHotelRefuseeRembourseEtAnnule() throws Exception {
        debutNominal("expiree");
        debitReussi("expiree");
        repondre(HttpMethod.POST, VOL + "/reservations/rv-1/confirmations", null, HttpStatus.OK, "{\"statut\":\"CONFIRMEE\"}");
        repondre(HttpMethod.POST, HOTEL + "/reservations/rh-1/confirmations", null, HttpStatus.CONFLICT,
                "{\"status\":409,\"detail\":\"Réservation expirée\"}");
        annulationsReussies(true);
        reserver("expiree", "alice", DEMANDE)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.cause").value("RESERVATION_EXPIREE"));
        serveur.verify();
        assertEquals(List.of("VOL_VERIFIER:OK", "VOL_RESERVER:OK", "HOTEL_RESERVER:OK", "PAIEMENT_DEBITER:OK",
                "VOL_CONFIRMER:OK", "HOTEL_CONFIRMER:REFUS", "PAIEMENT_ANNULER:OK", "HOTEL_ANNULER:OK", "VOL_ANNULER:OK"),
                etapesDuJournal("expiree"));
    }

    @Test
    void timeoutDuPaiementPuisTransactionRetrouveeParSaCle() throws Exception {
        debutNominal("timeout");
        serveur.expect(times(3), requestTo(PAIEMENT + "/comptes/C-001/debits")).andExpect(method(HttpMethod.POST))
                .andRespond(withException(new SocketTimeoutException("lecture trop longue")));
        repondre(HttpMethod.GET, PAIEMENT + "/transactions?cle=timeout-paiement", null, HttpStatus.OK,
                "[{\"id\":\"tx-1\",\"statut\":\"REUSSIE\"}]");
        confirmationsReussies();
        reserver("timeout", "alice", DEMANDE)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("CONFIRME"))
                .andExpect(jsonPath("$.transactionId").value("tx-1"));
        serveur.verify();
        assertEquals(List.of(200L, 400L), pauses.attentes());
    }

    @Test
    void paiementInjoignableDonneAVerifierSansAnnulerLesReservations() throws Exception {
        debutNominal("inconnu");
        serveur.expect(times(3), requestTo(PAIEMENT + "/comptes/C-001/debits")).andExpect(method(HttpMethod.POST))
                .andRespond(withException(new SocketTimeoutException("lecture trop longue")));
        serveur.expect(times(2), requestTo(PAIEMENT + "/transactions?cle=inconnu-paiement")).andExpect(method(HttpMethod.GET))
                .andRespond(withException(new SocketTimeoutException("lecture trop longue")));
        reserver("inconnu", "alice", DEMANDE)
                .andExpect(status().isAccepted())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.statut").value("A_VERIFIER"));
        serveur.verify();
        assertEquals("A_VERIFIER", sejour("inconnu").getStatut());
        assertEquals(null, sejour("inconnu").getTransactionId());
    }

    private Sejour sejourAVerifier(String cle) {
        LocalDateTime maintenant = LocalDateTime.of(2027, 6, 1, 10, 0);
        Sejour s = new Sejour();
        s.setId(java.util.UUID.randomUUID().toString());
        s.setCleIdempotence(cle);
        s.setEmpreinte("x");
        s.setClientId("alice");
        s.setStatut("A_VERIFIER");
        s.setVolId(1L);
        s.setNombrePlaces(2);
        s.setChambreId(5L);
        s.setNombreChambres(1);
        s.setDateDebut(LocalDate.of(2027, 7, 14));
        s.setDateFin(LocalDate.of(2027, 7, 16));
        s.setCompteNumero("C-001");
        s.setResaVolId("rv-1");
        s.setResaHotelId("rh-1");
        s.setMontantTotal(new java.math.BigDecimal("901.000"));
        s.setCreeA(maintenant);
        s.setMajA(maintenant);
        sejours.save(s);
        for (String etape : List.of("VOL_VERIFIER", "VOL_RESERVER", "HOTEL_RESERVER")) {
            ecrireEtape(s.getId(), etape, "OK");
        }
        return s;
    }

    private void ecrireEtape(String sejourId, String etape, String resultat) {
        EtapeSejour ligne = new EtapeSejour();
        ligne.setSejourId(sejourId);
        ligne.setEtape(etape);
        ligne.setResultat(resultat);
        ligne.setTentatives(1);
        ligne.setCreeA(LocalDateTime.of(2027, 6, 1, 10, 0));
        etapes.save(ligne);
    }

    @Test
    void repriseAVerifierAvecTransactionReussieFinitLeSejour() {
        sejourAVerifier("reprise-ok");
        repondre(HttpMethod.GET, PAIEMENT + "/transactions?cle=reprise-ok-paiement", null, HttpStatus.OK,
                "[{\"id\":\"tx-1\",\"statut\":\"REUSSIE\"}]");
        confirmationsReussies();
        assertEquals(1, reprise.reprendre());
        serveur.verify();
        assertEquals("CONFIRME", sejour("reprise-ok").getStatut());
        assertEquals("tx-1", sejour("reprise-ok").getTransactionId());
    }

    @Test
    void repriseAVerifierSansTransactionAnnuleTout() {
        sejourAVerifier("reprise-ko");
        repondre(HttpMethod.GET, PAIEMENT + "/transactions?cle=reprise-ko-paiement", null, HttpStatus.OK, "[]");
        annulationsReussies(false);
        assertEquals(1, reprise.reprendre());
        serveur.verify();
        assertEquals("ECHEC", sejour("reprise-ko").getStatut());
        assertEquals("SERVICE_INDISPONIBLE", sejour("reprise-ko").getCause());
    }

    @Test
    void repriseAVerifierAvecServiceToujoursInjoignableLaisseLeSejour() {
        sejourAVerifier("reprise-attente");
        serveur.expect(times(3), requestTo(PAIEMENT + "/transactions?cle=reprise-attente-paiement"))
                .andRespond(withException(new SocketTimeoutException("lecture trop longue")));
        reprise.reprendre();
        serveur.verify();
        assertEquals("A_VERIFIER", sejour("reprise-attente").getStatut());
        assertEquals(1, sejour("reprise-attente").getTentativesReprise());
    }

    @Test
    void repriseDUnSejourEnCoursNeRefaitPasLesEtapesTerminees() {
        Sejour s = sejourAVerifier("reprise-encours");
        s.setStatut("EN_COURS");
        s.setResaHotelId(null);
        s.setMontantTotal(null);
        s.setMajA(LocalDateTime.of(2027, 6, 1, 9, 0));
        sejours.save(s);
        etapes.findBySejourIdOrderByIdAsc(s.getId()).stream().filter(e -> e.getEtape().equals("HOTEL_RESERVER"))
                .forEach(etapes::delete);
        hotelReserve("reprise-encours");
        repondre(HttpMethod.GET, VOL + "/reservations/rv-1", null, HttpStatus.OK, "{\"id\":\"rv-1\",\"montantTotal\":501.000}");
        debitReussi("reprise-encours");
        confirmationsReussies();
        assertEquals(1, reprise.reprendre());
        serveur.verify();
        assertEquals("CONFIRME", sejour("reprise-encours").getStatut());
    }

    @Test
    void remboursementEnPanneDonneCompensationIncompletePuisLaRepriseTermine() throws Exception {
        debutNominal("panne-remb");
        debitReussi("panne-remb");
        repondre(HttpMethod.POST, VOL + "/reservations/rv-1/confirmations", null, HttpStatus.OK, "{\"statut\":\"CONFIRMEE\"}");
        repondre(HttpMethod.POST, HOTEL + "/reservations/rh-1/confirmations", null, HttpStatus.CONFLICT,
                "{\"status\":409,\"detail\":\"Réservation expirée\"}");
        serveur.expect(times(3), requestTo(PAIEMENT + "/transactions/tx-1/annulations")).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE).contentType(MediaType.APPLICATION_PROBLEM_JSON)
                        .body("{\"status\":503,\"detail\":\"Panne simulée\"}"));
        reserver("panne-remb", "alice", DEMANDE)
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.statut").value("COMPENSATION_INCOMPLETE"));
        serveur.verify();
        assertEquals("COMPENSATION_INCOMPLETE", sejour("panne-remb").getStatut());

        serveur.reset();
        annulationsReussies(true);
        assertEquals(1, reprise.reprendre());
        serveur.verify();
        assertEquals("ECHEC", sejour("panne-remb").getStatut());
        assertEquals("RESERVATION_EXPIREE", sejour("panne-remb").getCause());
    }

    @Test
    void rejeuAvecLaMemeCleNeFaitAucunAppelSortant() throws Exception {
        sejourConfirme("rejeu");
        serveur.verify();
        serveur.reset();
        String id = sejour("rejeu").getId();
        reserver("rejeu", "alice", DEMANDE)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.statut").value("CONFIRME"));
        reserver("rejeu", "alice", DEMANDE.replace("\"nombrePlaces\":2", "\"nombrePlaces\":3"))
                .andExpect(status().isUnprocessableContent());
        serveur.verify();
    }

    @Test
    void rejeuDUnEchecRenvoieLeMemeStatutEtLeMemeProbleme() throws Exception {
        volVerifie("2027-07-14T08:30:00.000Z");
        repondre(HttpMethod.POST, VOL + "/reservations", "echec-rejeu-vol", HttpStatus.CONFLICT,
                "{\"status\":409,\"detail\":\"Plus assez de places disponibles\"}");
        reserver("echec-rejeu", "alice", DEMANDE).andExpect(status().isConflict());
        serveur.reset();
        reserver("echec-rejeu", "alice", DEMANDE)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.cause").value("VOL_COMPLET"))
                .andExpect(jsonPath("$.detail").value("Plus assez de places disponibles"));
    }

    @Test
    void troisTentativesSurUn503AvecAttenteCroissanteEtServiceIndisponible() throws Exception {
        serveur.expect(times(3), requestTo(VOL + "/vols/1")).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE).contentType(MediaType.APPLICATION_PROBLEM_JSON)
                        .body("{\"status\":503,\"detail\":\"Panne simulée\"}"));
        reserver("indispo", "alice", DEMANDE)
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().exists("Retry-After"))
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.cause").value("SERVICE_INDISPONIBLE"));
        serveur.verify();
        assertEquals(List.of(200L, 400L), pauses.attentes());
        reserver("indispo", "alice", DEMANDE).andExpect(status().isServiceUnavailable());
    }

    @Test
    void retryAfterDuServiceEstRespecteJusquADeuxSecondes() throws Exception {
        serveur.expect(times(2), requestTo(VOL + "/vols/1")).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE).header("Retry-After", "1")
                        .contentType(MediaType.APPLICATION_PROBLEM_JSON).body("{\"detail\":\"Panne simulée\"}"));
        serveur.expect(requestTo(VOL + "/vols/1")).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE).header("Retry-After", "30")
                        .contentType(MediaType.APPLICATION_PROBLEM_JSON).body("{\"detail\":\"Panne simulée\"}"));
        reserver("retry-after", "alice", DEMANDE).andExpect(status().isServiceUnavailable());
        assertEquals(List.of(1000L, 1000L), pauses.attentes());
    }

    @Test
    void pasDeNouvelleTentativeSurUn409() throws Exception {
        volVerifie("2027-07-14T08:30:00.000Z");
        repondre(HttpMethod.POST, VOL + "/reservations", "un-seul-vol", HttpStatus.CONFLICT, "{\"detail\":\"Plus assez de places disponibles\"}");
        reserver("un-seul", "alice", DEMANDE).andExpect(status().isConflict());
        serveur.verify();
        assertTrue(pauses.attentes().isEmpty());
    }

    @Test
    void disjoncteurOuvertApresCinqEchecsPuisFermeParLEssai() {
        for (int i = 0; i < 5; i++) {
            serveur.expect(requestTo(HOTEL + "/chambres/1")).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        }
        for (int i = 0; i < 5; i++) {
            org.junit.jupiter.api.Assertions.assertNotNull(client.appeler(ServiceDistant.HOTEL, HttpMethod.GET, "/chambres/1", null, null));
        }
        assertEquals("OPEN", client.disjoncteur(ServiceDistant.HOTEL).etat().name());
        serveur.verify();
        serveur.reset();

        var refus = client.appeler(ServiceDistant.HOTEL, HttpMethod.GET, "/chambres/1", null, null);
        assertTrue(refus.inconnue());
        assertTrue(refus.erreur().contains("Disjoncteur ouvert"));
        serveur.verify();

        horloge.avancer(Duration.ofSeconds(21));
        assertEquals("HALF_OPEN", client.disjoncteur(ServiceDistant.HOTEL).etat().name());
        serveur.expect(requestTo(HOTEL + "/chambres/1")).andRespond(withStatus(HttpStatus.OK)
                .contentType(MediaType.APPLICATION_JSON).body("{\"id\":1}"));
        var essai = client.appeler(ServiceDistant.HOTEL, HttpMethod.GET, "/chambres/1", null, null);
        assertTrue(essai.reussie());
        assertEquals("CLOSED", client.disjoncteur(ServiceDistant.HOTEL).etat().name());
        serveur.verify();
    }

    @Test
    void lesRefus4xxNeComptentPasCommeDesEchecsDuDisjoncteur() {
        serveur.expect(times(6), requestTo(HOTEL + "/chambres/9")).andRespond(withStatus(HttpStatus.NOT_FOUND)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON).body("{\"detail\":\"introuvable\"}"));
        for (int i = 0; i < 6; i++) {
            assertTrue(client.appeler(ServiceDistant.HOTEL, HttpMethod.GET, "/chambres/9", null, null).refusMetier());
        }
        assertEquals("CLOSED", client.disjoncteur(ServiceDistant.HOTEL).etat().name());
    }

    @Test
    void cloisonnementRefuseImmediatementQuandDixAppelsSontEnCours() throws Exception {
        for (int i = 0; i < 10; i++) {
            assertTrue(client.cloisonnement(ServiceDistant.VOL).essayerEntrer());
        }
        try {
            reserver("cloison", "alice", DEMANDE)
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.cause").value("SERVICE_INDISPONIBLE"));
            serveur.verify();
            assertEquals("CLOSED", client.disjoncteur(ServiceDistant.VOL).etat().name());
        } finally {
            for (int i = 0; i < 10; i++) {
                client.cloisonnement(ServiceDistant.VOL).sortir();
            }
        }
    }

    @Test
    void delaiGlobalDepasseAvantLePaiementCompenseEtDonneServiceIndisponible() throws Exception {
        pauses.sauterAuProchainAppel(200);
        serveur.expect(requestTo(VOL + "/vols/1")).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        volVerifie("2027-07-14T08:30:00.000Z");
        reserver("delai", "alice", DEMANDE)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.cause").value("SERVICE_INDISPONIBLE"));
        serveur.verify();
    }

    @Test
    void securiteJetonObligatoire() throws Exception {
        mvc.perform(get("/sejours")).andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"));
        mvc.perform(get("/sejours").header("Authorization", "Bearer abc.def.ghi")).andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer error=\"invalid_token\""));
        mvc.perform(get("/sejours").header("X-API-Key", CLE_API)).andExpect(status().isUnauthorized());
        mvc.perform(post("/sejours").contentType(MediaType.APPLICATION_JSON).content(DEMANDE)).andExpect(status().isUnauthorized());
        lire("/sejours", "alice").andExpect(status().isOk());
    }

    @Test
    void santeSansCleDApiEtEtatDesDisjoncteurs() throws Exception {
        serveur.expect(manyTimes(), requestTo(VOL + "/")).andExpect(header("X-API-Key", CLE_API))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        serveur.expect(manyTimes(), requestTo(HOTEL + "/")).andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        serveur.expect(manyTimes(), requestTo(PAIEMENT + "/")).andRespond(withException(new SocketTimeoutException("hors service")));
        mvc.perform(get("/sante"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vol.joignable").value(true))
                .andExpect(jsonPath("$.vol.disjoncteur").value("CLOSED"))
                .andExpect(jsonPath("$.hotel.joignable").value(true))
                .andExpect(jsonPath("$.paiement.joignable").value(false));
    }

    @Test
    void controleDAccesParProprietaireEtParRole() throws Exception {
        mvc.perform(post("/sejours").header("Authorization", jeton("alice")).contentType(MediaType.APPLICATION_JSON).content(DEMANDE))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/sejours").header("Authorization", jetonAdmin()).header("Idempotency-Key", "adm")
                .contentType(MediaType.APPLICATION_JSON).content(DEMANDE)).andExpect(status().isForbidden());

        sejourConfirme("acces");
        String id = sejour("acces").getId();
        lire("/sejours/" + id, "alice").andExpect(status().isOk());
        lire("/sejours/" + id, "bob").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Ce séjour appartient à un autre client"));
        lire("/sejours/" + id + "/journal", "bob").andExpect(status().isForbidden());
        lire("/sejours/" + id + "/journal", "alice").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(6));
        annuler(id, "bob").andExpect(status().isForbidden());
        mvc.perform(get("/sejours/" + id).header("Authorization", jetonAdmin())).andExpect(status().isOk());
        mvc.perform(get("/sejours/" + id + "/journal").header("Authorization", jetonAdmin())).andExpect(status().isOk());
        mvc.perform(get("/sejours").header("Authorization", jetonAdmin())).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/sejours?clientId=bob").header("Authorization", jetonAdmin())).andExpect(jsonPath("$.length()").value(0));
        lire("/sejours/inexistant", "alice").andExpect(status().isNotFound());
        lire("/sejours", "alice").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        lire("/sejours", "bob").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        lire("/sejours?statut=CONFIRME", "alice").andExpect(jsonPath("$.length()").value(1));
        lire("/sejours?statut=ECHEC", "alice").andExpect(jsonPath("$.length()").value(0));
        lire("/sejours?statut=BIZARRE", "alice").andExpect(status().isBadRequest());
        reserver("acces", "bob", DEMANDE).andExpect(status().isUnprocessableContent());
    }

    @Test
    void annulationDUnSejourConfirme() throws Exception {
        sejourConfirme("annulation");
        serveur.verify();
        serveur.reset();
        String id = sejour("annulation").getId();
        annulationsReussies(true);
        annuler(id, "alice").andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("ANNULE"));
        serveur.verify();
        assertEquals("ANNULE", sejour("annulation").getStatut());
        serveur.reset();
        annuler(id, "alice").andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("ANNULE"));
        reserver("annulation", "alice", DEMANDE).andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("ANNULE"));
        serveur.verify();
    }

    @Test
    void annulerUnSejourNonConfirmeDonne409() throws Exception {
        volVerifie("2027-07-15T08:30:00.000Z");
        reserver("non-confirme", "alice", DEMANDE).andExpect(status().isConflict());
        annuler(sejour("non-confirme").getId(), "alice").andExpect(status().isConflict());
    }

    @Test
    void validationDesEntrees() throws Exception {
        reserver("v1", "alice", DEMANDE.replace("\"volId\":1", "\"volId\":\"un\"")).andExpect(status().isBadRequest());
        reserver("v2", "alice", DEMANDE.replace("\"nombrePlaces\":2", "\"nombrePlaces\":0")).andExpect(status().isBadRequest());
        reserver("v3", "alice", DEMANDE.replace("2027-07-14", "14/07/2027")).andExpect(status().isBadRequest());
        reserver("v4", "alice", DEMANDE.replace("\"dateFin\":\"2027-07-16\"", "\"dateFin\":\"2027-07-14\"")).andExpect(status().isBadRequest());
        reserver("v5", "alice", DEMANDE.replace("C-001", "compte invalide")).andExpect(status().isBadRequest());
        reserver("v6", "alice", "{pas du json").andExpect(status().isBadRequest());
        reserver("x".repeat(91), "alice", DEMANDE).andExpect(status().isBadRequest());
        mvc.perform(post("/sejours").header("Authorization", jeton("alice"))
                .contentType(MediaType.APPLICATION_JSON).content(DEMANDE)).andExpect(status().isBadRequest());
        mvc.perform(post("/sejours").header("Authorization", jeton("alice")).header("Idempotency-Key", "t")
                .contentType(MediaType.TEXT_PLAIN).content("abc")).andExpect(status().isUnsupportedMediaType());
        mvc.perform(get("/sejours").header("Authorization", jeton("alice")).accept(MediaType.APPLICATION_XML))
                .andExpect(status().isNotAcceptable());
        assertFalse(sejours.findByCleIdempotence("v1").isPresent());
    }

    @Test
    void lIdentifiantDeCorrelationEstTransmisAuxServices() throws Exception {
        volVerifie("2027-07-15T08:30:00.000Z");
        serveur.reset();
        attendre(HttpMethod.GET, VOL + "/vols/1", null).andExpect(header("X-Correlation-ID", "corr-42"))
                .andRespond(withStatus(HttpStatus.OK).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"dateDepart\":\"2027-07-15T08:30:00.000Z\"}"));
        mvc.perform(post("/sejours").header("Authorization", jeton("alice")).header("Idempotency-Key", "corr")
                        .header("X-Correlation-ID", "corr-42").contentType(MediaType.APPLICATION_JSON).content(DEMANDE))
                .andExpect(header().string("X-Correlation-ID", "corr-42"));
        serveur.verify();
        String corps = lire("/sejours/" + sejour("corr").getId(), "alice").andReturn().getResponse().getContentAsString();
        assertEquals("corr", JsonPath.read(corps, "$.cleIdempotence"));
    }
}
