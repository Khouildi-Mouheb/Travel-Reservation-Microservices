# Travel-Reservation-Microservices

Tour Operator : réservation de séjours (vol, hôtel, paiement) en microservices.

**Groupe :** Mouheb Khouildi, Lina Berez, Hazem Haddar, Heni Abid
**Dépôt git :** [https://github.com/Khouildi-Mouheb/Travel-Reservation-Microservices](https://github.com/Khouildi-Mouheb/Travel-Reservation-Microservices)
**Modules :** Services Web (M. Mohamed Ramzi Haddad) et SOA / architecture microservices (ENIT)

Un client réserve un séjour (un vol, une chambre d'hôtel pendant plusieurs nuits, et le paiement) en **un seul appel** à un orchestrateur. Si une étape échoue, l'orchestrateur **annule tout ce qui avait déjà été fait** (compensation). Les services sont en **Spring Boot 4 / Java 21** ; l'orchestrateur utilise **PostgreSQL 17**, les autres services **MariaDB 10.4**. Tout se lance avec **Docker Compose**.

```mermaid
flowchart LR
    C["Client"] -->|POST /api/v1/auth/token puis Bearer JWT| O["Orchestrateur :8080"]
    O -->|X-API-Key| V["Vol :8081"]
    O -->|X-API-Key| H["Hôtel :8082 - version A ou B"]
    O -->|X-API-Key| P["Paiement :8083"]
    V --- DV[("vol_db")]
    H --- DH[("hotel_db")]
    P --- DP[("paiement_db")]
    O --- DO[("orchestrateur_db")]
```

## Les services

| Service | Rôle | Port | Base | Contrat OpenAPI | Documentation |
| --- | --- | --- | --- | --- | --- |
| `orchestrateur-service` | Réserve, consulte, annule un séjour (saga et compensation), authentifie les clients (JWT), enregistre des métriques | 8080 | `orchestrateur_db` (PostgreSQL) | [openapi.yaml](orchestrateur-service/src/main/resources/static/openapi.yaml) | [API](docs/02-api/orchestrateur-service.md) |
| `vol-service` | Vols et réservations de places | 8081 | `vol_db` | [openapi.yaml](vol-service/src/main/resources/static/openapi.yaml) | [API](docs/02-api/vol-service.md) |
| `hotel-service-robuste` (B) | Chambres et réservations, disponibilité nuit par nuit | 8082 | `hotel_db` | [openapi.yaml](hotel-service-robuste/src/main/resources/static/openapi.yaml) | [API](docs/02-api/hotel-service-robuste.md) |
| `hotel-service-simple` (A) | Même contrat que B, garanties réduites (pour comparer) | 8082 | `hotel_simple_db` | [openapi.yaml](hotel-service-simple/src/main/resources/static/openapi.yaml) | [API](docs/02-api/hotel-service-simple.md) |
| `paiement-service` | Comptes et journal de transactions | 8083 | `paiement_db` | [openapi.yaml](paiement-service/src/main/resources/static/openapi.yaml) | [API](docs/02-api/paiement-service.md) |

L'Hôtel A et l'Hôtel B utilisent le même port : on lance **l'un ou l'autre**, jamais les deux. Chaque service affiche sa documentation interactive sur `http://localhost:<port>/swagger-ui.html`.

## Démarrage rapide

Il suffit d'avoir Docker :

```bash
docker compose up --build        # lance les 4 services, PostgreSQL et MariaDB
curl http://localhost:8080/sante # vérifie que tout répond
docker compose down              # arrête tout (les données sont conservées)
```

Les routes métier commencent par `/api/v1`. Ports, traces avec Jaeger, HTTPS, variables d'environnement et dépannage : [docs/05-demarrage.md](docs/05-demarrage.md).

## Documents

| Document | Contenu |
| --- | --- |
| [docs/00-page-de-garde.md](docs/00-page-de-garde.md) | Noms du groupe, lien du dépôt, liste des documents |
| [docs/01-architecture.md](docs/01-architecture.md) | Périmètre, décisions de conception, diagrammes, modèle de données |
| [docs/02-api/](docs/02-api/) | Documentation de l'API de chaque service (tableaux, exemples réels, erreurs) |
| [docs/03-bonnes-pratiques-et-codes-http.md](docs/03-bonnes-pratiques-et-codes-http.md) | Bonnes pratiques REST, validation, versionnement, `ETag`, codes HTTP, comparaison Hôtel A et B, sécurité (clé d'API, JWT, rôles, HTTPS) |
| [docs/04-orchestrateur-patterns-soa.md](docs/04-orchestrateur-patterns-soa.md) | Patterns de l'orchestrateur reliés au module SOA |
| [docs/05-demarrage.md](docs/05-demarrage.md) | Procédure de mise en marche |
| [docs/06-tests-et-preuves.md](docs/06-tests-et-preuves.md) | Tests, preuves exécutées, liste des captures |

## Preuves

Les sorties réelles (tests, scénarios sur MariaDB 10.4, collections Postman, tables) sont dans [docs/preuves/](docs/preuves/). Le détail, avec ce qui a été exécuté et ce qui ne l'a pas été, est dans [docs/06-tests-et-preuves.md](docs/06-tests-et-preuves.md).

## Limites connues

- Jeton JWT HS256 émis et vérifié par l'orchestrateur lui-même : pas de fournisseur d'identité externe (OIDC / Keycloak), pas de refresh token ni de révocation, pas de limitation des tentatives de connexion.
- HTTPS est disponible avec le profil `tls`, avec un certificat auto-signé de démonstration ; le démarrage par défaut reste en HTTP.
- Un client peut payer avec n'importe quel `compteNumero` : le service Paiement ne connaît pas le propriétaire d'un compte.
- Pas de file de messages ni d'outbox : si l'orchestrateur tombe en pleine saga, c'est la tâche de reprise qui finit le travail au redémarrage.
- Les traces OpenTelemetry sont dans les journaux (`traceId`, `spanId`) et dans Jaeger si on le lance ; les journaux ne sont pas centralisés. Les métriques de l'orchestrateur sont en base et lues par `GET /api/v1/metriques`.
- L'Hôtel A n'a pas d'`ETag` ni de `If-Match`, contrairement à Vol, Hôtel B, Paiement et l'orchestrateur.
- Pas d'outil de migration de base : après un changement de tables, il faut recréer les bases (`docker compose down -v`).
- Une « chambre » est un type de chambre (avec un nombre total), pas une chambre physique numérotée.
