# 06. Tests et preuves

Tests et preuves du projet. Tout ce qui est cité ici vient d'**exécutions réelles** du 27/12/2026 (JDK 21.0.13, Maven 3.9.9, MariaDB 10.4.34 dans Docker). Ce qui n'a pas été exécuté est signalé « non exécuté ».

## 1. Tests automatisés (`mvn -q test`, profil `h2`, JDK 21)

| Projet | Tests | Ce qu'ils couvrent | Preuve |
| --- | --- | --- | --- |
| vol-service | 19 | CRUD, stock atomique, idempotence, expiration (horloge simulée), concurrence, erreurs, Swagger | [mvn-test-vol-service.txt](preuves/mvn-test-vol-service.txt) |
| hotel-service-robuste (B) | 28 | disponibilité par nuit, idempotence, expiration, concurrence, simulation, Swagger | [mvn-test-hotel-service-robuste.txt](preuves/mvn-test-hotel-service-robuste.txt) |
| hotel-service-simple (A) | 11 | contrat identique à B, compteur, absence d'idempotence, Swagger | [mvn-test-hotel-service-simple.txt](preuves/mvn-test-hotel-service-simple.txt) |
| paiement-service | 26 | comptes, débit atomique, idempotence, annulation, rejeux, erreurs, Swagger | [mvn-test-paiement-service.txt](preuves/mvn-test-paiement-service.txt) |
| orchestrateur-service | 43 | saga et compensations (30), JWT et rôles (11), Swagger (2) | [mvn-test-orchestrateur-service.txt](preuves/mvn-test-orchestrateur-service.txt) |
| **Total** | **127** | 0 échec, 0 erreur | |

Commande : `cd <projet> && mvn test`.

## 2. Exécuté / non exécuté

| Vérification | État | Détail |
| --- | --- | --- |
| Tests des 5 projets avec JDK 21 | **exécuté** | 127 tests, 0 échec |
| MariaDB réelle | **exécuté** | MariaDB 10.4.34 (Docker) : bases et tables créées par `schema.sql` ([mariadb-tables.txt](preuves/mariadb-tables.txt)) |
| Démarrage des 4 services sur MariaDB | **exécuté** | `scripts/demarrer-tout.sh --profil mariadb` |
| Swagger UI et `openapi.yaml` (5 services) | **exécuté** | 200 ; `openapi.yaml` validés par openapi-spec-validator ([swagger-ui.txt](preuves/swagger-ui.txt)) |
| Scénarios (a) à (m) | **exécuté** | [scenarios.txt](preuves/scenarios.txt) |
| Panne de l'hôtel et disjoncteur | **exécuté** | [disjoncteur.txt](preuves/disjoncteur.txt) |
| Hôtel A en vrai (comparaison) | **exécuté** | section « comparaison » de `scenarios.txt` |
| Collections Postman avec newman 6.2.3 | **exécuté** | 5 collections, 0 échec ([postman-newman.txt](preuves/postman-newman.txt)) |
| JWT : 401, 403, 429 | **exécuté** | [securite.txt](preuves/securite.txt) |
| Appels directs aux services | **exécuté** | [exemples-api.txt](preuves/exemples-api.txt) |
| Délai de lecture de 3 s dépassé via l'orchestrateur | **partiel** | retard simulé testé en direct sur Paiement ; le dépassement côté orchestrateur n'est vérifié que par les tests à services simulés |
| Scripts PowerShell (`.ps1`) | **non exécuté** | non écrits ; les scripts `.sh` s'exécutent sous Git Bash ou WSL |
| Rendu des diagrammes Mermaid (outil `mmdc`) | **non exécuté** | relus à la main ; GitHub les affiche |
| Test de charge k6 | **non exécuté** | outil absent |
| Keycloak (OIDC) | **non réalisé** | piste d'évolution, voir [03](03-bonnes-pratiques-et-codes-http.md#6-sécurité) |
| Vérification de Postman dans l'application Postman | **non exécuté** | newman (même moteur) uniquement |
| Captures d'écran | **partiel** | 6 captures dans `docs/captures/` (Swagger UI, `/sante`) ; les autres sont à ajouter |

## 3. Scénarios de démonstration

Lancement : `./scripts/scenarios.sh principal` (puis `panne` et `comparaison`). Chaque commande, son statut et son corps sont écrits dans [scenarios.txt](preuves/scenarios.txt) ; jetons et clé d'API sont masqués.

| Scénario | Résultat obtenu |
| --- | --- |
| (a) séjour nominal | 201 `CONFIRME`, solde 9549,5, journal de 6 étapes |
| (b) rejeu | même clé et même demande : 200 ; même clé, autre demande : 422 |
| (c) refus métier | `VOL_COMPLET`, « Chambre complète la nuit du … », `DATES_INCOHERENTES` : 409, stocks inchangés |
| (d) solde insuffisant | 409 `SOLDE_INSUFFISANT` ; hôtel et vol annulés ; statut `ECHEC` |
| (e) annulation | `ANNULE` ; vol remis à 3, solde remis à 10000 |
| (f) paiement lent | appel direct avec 3500 ms de retard : 3,55 s ; 503 avec `Retry-After: 2` |
| (g) hôtel arrêté | 503 `SERVICE_INDISPONIBLE`, puis « Disjoncteur ouvert » ; `/sante` : `OPEN` |
| (h) sans clé d'API | 401 + `WWW-Authenticate: ApiKey` |
| (i) types de contenu | 415 (corps non JSON), 406, 400 |
| (j) JWT | sans jeton, jeton falsifié ou clé seule : 401 ; autre client : 403 ; admin qui crée : 403 ; admin qui lit : 200 |
| (j bis) limitation | 5 fois 401 puis 429 avec `Retry-After` ; de nouveau 200 après 62 s |
| (k) hôtel A contre B | A : deux réservations pour la même clé ; B : une seule |
| (l) disponibilités | calcul nuit par nuit |
| (m) corrélation | même `X-Correlation-ID` retrouvé dans les journaux |

Extrait réel du scénario (d), journal inclus dans `scenarios.txt` :

```
HTTP 409
{"detail":"Solde insuffisant","status":409,"title":"Séjour en échec : SOLDE_INSUFFISANT","cause":"SOLDE_INSUFFISANT","sejourId":"e282976a-afd5-426b-a5ef-31b4234a05d8"}
```

## 4. Graphiques

Les diagrammes Mermaid de [01-architecture.md](01-architecture.md) (architecture, séquence d'un séjour réussi, échec du paiement) tiennent lieu de graphiques. Aucun test de charge n'a été fait.

## 5. Captures d'écran

Les captures sont rangées dans `docs/captures/`, au format `NN-nom.png` : Swagger UI des cinq services et état de santé de l'orchestrateur (`/sante`, trois services joignables, disjoncteurs `CLOSED`).
