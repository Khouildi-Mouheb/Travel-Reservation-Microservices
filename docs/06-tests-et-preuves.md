# 06. Tests et preuves

Tests et preuves du projet. Tout ce qui est cité ici vient d'**exécutions réelles** du 27/12/2026 (JDK 21.0.12.1, Maven 3.9.16, MariaDB 10.4 et PostgreSQL 17 dans Docker). Ce qui n'a pas été exécuté est signalé « non exécuté ».

## 1. Tests automatisés (`mvn test`, JDK 21)

| Projet | Tests | Ce qu'ils couvrent | Preuve |
| --- | --- | --- | --- |
| vol-service | 75 | CRUD, stock atomique, idempotence, expiration (horloge simulée), concurrence, erreurs, validation champ par champ, `ETag`, trace, Swagger | [mvn-test-vol-service.txt](preuves/mvn-test-vol-service.txt) |
| hotel-service-robuste (B) | 86 | disponibilité par nuit, idempotence, expiration, concurrence, simulation, validation champ par champ, `ETag`, trace, Swagger | [mvn-test-hotel-service-robuste.txt](preuves/mvn-test-hotel-service-robuste.txt) |
| hotel-service-simple (A) | 63 | contrat identique à B, compteur, absence d'idempotence, validation champ par champ, trace, Swagger | [mvn-test-hotel-service-simple.txt](preuves/mvn-test-hotel-service-simple.txt) |
| paiement-service | 56 | comptes, débit atomique, idempotence, annulation, rejeux, erreurs, validation champ par champ, `ETag`, trace, Swagger | [mvn-test-paiement-service.txt](preuves/mvn-test-paiement-service.txt) |
| orchestrateur-service | 80 | saga, annulations, reprise, idempotence, sécurité, métriques, `ETag`, Swagger (20) ; tentatives et disjoncteur (5) ; validation (53) ; trace vers les trois services (2) | [mvn-test-orchestrateur-service.txt](preuves/mvn-test-orchestrateur-service.txt) |
| **Total** | **360** | 0 échec, 0 erreur | |

Commande : `cd <projet> && mvn test`.

## 2. Exécuté / non exécuté

| Vérification | État | Détail |
| --- | --- | --- |
| Tests des 5 projets avec JDK 21 | **exécuté** | 360 tests, 0 échec |
| Bases réelles | **exécuté** | MariaDB 10.4.34 pour Vol, Hôtel et Paiement ([mariadb-tables.txt](preuves/mariadb-tables.txt)), PostgreSQL 17 pour l'orchestrateur ([orchestrateur.txt](preuves/orchestrateur.txt)) |
| Démarrage de tous les services | **exécuté** | `docker compose up --build` |
| Swagger UI et `openapi.yaml` (5 services) | **exécuté** | 200 ([swagger-ui.txt](preuves/swagger-ui.txt), [orchestrateur.txt](preuves/orchestrateur.txt)) |
| Validation des entrées sur les services réels | **exécuté** | [validation.txt](preuves/validation.txt) |
| `ETag`, 304, 412, modifications simultanées | **exécuté** | [etag.txt](preuves/etag.txt) |
| Même `traceId` dans les quatre services, et dans Jaeger | **exécuté** | [trace.txt](preuves/trace.txt) |
| HTTPS : quatre services avec le profil `tls`, séjour nominal | **exécuté** | [tls.txt](preuves/tls.txt) |
| HTTPS dans un navigateur et dans l'application Postman | **non exécuté** | vérifié avec curl et un client Python |
| Contrats `openapi.yaml` valides et conformes au code | **exécuté** | Redocly CLI : 5 contrats valides ; routes et paramètres comparés au code ([conformite-openapi.txt](preuves/conformite-openapi.txt)) |
| Pannes réelles, reprise et disjoncteur | **exécuté** | [orchestrateur.txt](preuves/orchestrateur.txt) |
| Délai de lecture de 3 s dépassé | **exécuté** | Paiement figé : 3 tentatives, puis 202 `A_VERIFIER` |
| Hôtel A en vrai (comparaison) | **exécuté** | [scenarios.txt](preuves/scenarios.txt), scénario (k) |
| Collections Postman avec newman 6 | **exécuté** | 5 collections, 0 échec, avec l'Hôtel B puis l'Hôtel A ([postman-newman.txt](preuves/postman-newman.txt)) |
| JWT : 401 et 403 | **exécuté** | [orchestrateur.txt](preuves/orchestrateur.txt) |
| Appels directs aux services | **exécuté** | [exemples-api.txt](preuves/exemples-api.txt) |
| Rendu des diagrammes Mermaid (outil `mmdc`) | **non exécuté** | relus à la main ; GitHub les affiche |
| Test de charge k6 | **non exécuté** | outil absent |
| Keycloak (OIDC) | **non réalisé** | piste d'évolution, voir [03](03-bonnes-pratiques-et-codes-http.md#6-sécurité) |
| Vérification de Postman dans l'application Postman | **non exécuté** | newman (même moteur) uniquement |
| Captures d'écran | **partiel** | 4 captures dans `docs/captures/` (Swagger UI de Vol, Hôtel A, Hôtel B et Paiement) |

## 3. Scénarios de démonstration

**Orchestrateur**, avec les vrais services ([orchestrateur.txt](preuves/orchestrateur.txt)) :

| Scénario | Résultat obtenu |
| --- | --- |
| Séjour nominal | 201 `CONFIRME`, journal de 6 étapes |
| Paiement arrêté puis relancé | 202 `A_VERIFIER`, puis `CONFIRME` par la reprise, un seul débit |
| Paiement figé | 3 tentatives de 3 s, puis 202 `A_VERIFIER` |
| Solde insuffisant | 409 `SOLDE_INSUFFISANT`, vol et hôtel annulés |
| Annulation par le client | 200 `ANNULE`, place et argent rendus |
| Hôtel arrêté | 503 `SERVICE_INDISPONIBLE`, vol annulé, disjoncteur `OPEN` |
| Redémarrage de l'orchestrateur | données conservées |
| JWT | sans jeton ou jeton falsifié : 401 ; autre client : 403 ; admin : lit (200), ne réserve pas (403) |
| Corrélation | même `X-Correlation-ID` dans les journaux des quatre services |

**Appels directs aux services** ([scenarios.txt](preuves/scenarios.txt), clé d'API masquée) :

| Scénario | Résultat obtenu |
| --- | --- |
| (f) paiement lent | 3500 ms de retard simulé : 3,52 s ; panne simulée : 503 avec `Retry-After: 2` |
| (h) sans clé d'API | 401 + `WWW-Authenticate: ApiKey` |
| (i) types de contenu | 415, 406, 400 |
| (k) hôtel A contre B | A : deux réservations pour la même clé ; B : une seule |
| (l) disponibilités | calcul nuit par nuit |

## 4. Graphiques

Les diagrammes Mermaid de [01-architecture.md](01-architecture.md) (architecture, séquence d'un séjour réussi, échec du paiement) tiennent lieu de graphiques. Aucun test de charge n'a été fait.

## 5. Captures d'écran

Les captures sont rangées dans `docs/captures/`, au format `NN-nom.png` : Swagger UI de Vol, Hôtel A, Hôtel B et Paiement. Elles ont été prises avant l'ajout de `/api/v1` : les routes affichées sont sans ce préfixe.
