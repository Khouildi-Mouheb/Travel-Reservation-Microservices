# Travel-Reservation-Microservices

**Tour Operator** : réservation de séjours (vol, hôtel, paiement) en microservices.

Un client réserve un séjour (un vol, une chambre d'hôtel pendant plusieurs nuits et le paiement) en **un seul appel** à un orchestrateur. Si une étape échoue, l'orchestrateur **annule tout ce qui avait déjà été fait** (compensation), et le client ne se retrouve jamais avec un vol réservé sans hôtel payé.

**Groupe :** Mouheb Khouildi, Lina Berez, Hazem Haddar, Heni Abid

**Dépôt :** https://github.com/Khouildi-Mouheb/Travel-Reservation-Microservices

## Points forts

- **Orchestration avec compensation** : séjour en 6 étapes, annulations dans l'ordre inverse, journal de chaque étape.
- **Idempotence** : une clé `Idempotency-Key` et une empreinte de la demande évitent les doubles réservations et les doubles débits.
- **Résilience** : délais, nouvelles tentatives, disjoncteur, cloisonnement, reprise planifiée des séjours bloqués.
- **Sécurité** : clé d'API entre services, jeton JWT et rôles `CLIENT` / `ADMIN` sur l'orchestrateur, HTTPS en option.
- **API versionnée** (`/api/v1`), erreurs en `application/problem+json`, `ETag` / `If-Match`, contrat OpenAPI pour chaque service.
- **Observabilité** : `X-Correlation-ID`, traces OpenTelemetry (Jaeger en option), métriques de l'orchestrateur.
- **Deux versions du service Hôtel** (simple et robuste) pour comparer leurs garanties derrière le même orchestrateur.

## Architecture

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

Seul l'orchestrateur appelle les trois autres services, qui ne se parlent jamais entre eux. Chaque service a sa propre base : l'orchestrateur utilise **PostgreSQL 17**, les autres **MariaDB 10.4**. Les décisions de conception sont détaillées dans [docs/01-architecture.md](docs/01-architecture.md).

## Les services

| Service | Rôle | Port | Base | Contrat | Documentation |
| --- | --- | --- | --- | --- | --- |
| `orchestrateur-service` | Réserve, consulte et annule un séjour, authentifie les clients (JWT), enregistre des métriques | 8080 | `orchestrateur_db` | [openapi.yaml](orchestrateur-service/src/main/resources/static/openapi.yaml) | [API](docs/02-api/orchestrateur-service.md) |
| `vol-service` | Vols et réservations de places | 8081 | `vol_db` | [openapi.yaml](vol-service/src/main/resources/static/openapi.yaml) | [API](docs/02-api/vol-service.md) |
| `hotel-service-robuste` (B) | Chambres et réservations, disponibilité nuit par nuit | 8082 | `hotel_db` | [openapi.yaml](hotel-service-robuste/src/main/resources/static/openapi.yaml) | [API](docs/02-api/hotel-service-robuste.md) |
| `hotel-service-simple` (A) | Même contrat que B, garanties réduites (pour comparer) | 8082 | `hotel_simple_db` | [openapi.yaml](hotel-service-simple/src/main/resources/static/openapi.yaml) | [API](docs/02-api/hotel-service-simple.md) |
| `paiement-service` | Comptes et journal de transactions | 8083 | `paiement_db` | [openapi.yaml](paiement-service/src/main/resources/static/openapi.yaml) | [API](docs/02-api/paiement-service.md) |

L'Hôtel A et l'Hôtel B utilisent le même port : on lance **l'un ou l'autre**. Chaque service affiche sa documentation interactive sur `http://localhost:<port>/swagger-ui.html`.

## Démarrage rapide

Seul prérequis : **Docker** avec Compose.

```bash
docker compose up --build         # lance les 4 services, PostgreSQL et MariaDB
curl http://localhost:8080/sante  # vérifie que tout répond
docker compose down               # arrête tout, les données sont conservées
```

Ports, réglages, traces avec Jaeger, HTTPS et dépannage : [docs/05-demarrage.md](docs/05-demarrage.md).

## Premier appel

Les routes métier commencent par `/api/v1`. Comptes de démonstration : `client-demo` / `Demo-Client-1` (rôle `CLIENT`).

```bash
curl -X POST http://localhost:8080/api/v1/auth/token \
  -H "Content-Type: application/json" \
  -d '{"clientId":"client-demo","clientSecret":"Demo-Client-1"}'
```

La réponse contient un `access_token`, à envoyer ensuite avec `Authorization: Bearer <access_token>` sur `/api/v1/sejours`. Les bases sont vides au départ : la collection Postman de l'orchestrateur (`orchestrateur-service/postman/`) crée un vol, une chambre et un compte, puis joue tous les cas (séjour réussi, rejeu, refus, compensation, annulation).

## Documentation

| Document | Contenu |
| --- | --- |
| [docs/00-page-de-garde.md](docs/00-page-de-garde.md) | Noms du groupe, lien du dépôt, liste des documents |
| [docs/01-architecture.md](docs/01-architecture.md) | Périmètre, décisions de conception, diagrammes, modèle de données |
| [docs/02-api/](docs/02-api/) | Documentation de l'API de chaque service : routes, exemples réels, erreurs |
| [docs/03-bonnes-pratiques-et-codes-http.md](docs/03-bonnes-pratiques-et-codes-http.md) | Bonnes pratiques REST, validation, versionnement, `ETag`, codes HTTP, comparaison Hôtel A et B, sécurité |
| [docs/04-orchestrateur-patterns-soa.md](docs/04-orchestrateur-patterns-soa.md) | Patterns de l'orchestrateur reliés au module SOA : orchestration, tolérance aux pannes, garanties, convergence |
| [docs/05-demarrage.md](docs/05-demarrage.md) | Procédure de mise en marche |
| [docs/06-tests-et-preuves.md](docs/06-tests-et-preuves.md) | Tests, preuves exécutées, captures |

## Tests et preuves

Chaque projet se teste avec `mvn test` (tests unitaires et d'intégration, base H2 en mémoire). Les sorties réelles des tests, des scénarios, des collections Postman et des tables sont dans [docs/preuves/](docs/preuves/), et les captures d'écran dans [docs/captures/](docs/captures/). Le détail de ce qui a été exécuté est dans [docs/06-tests-et-preuves.md](docs/06-tests-et-preuves.md).

## Structure du dépôt

```
.
├── docs/                    documentation, preuves et captures
├── orchestrateur-service/   orchestration du séjour, JWT, métriques (8080)
├── vol-service/             vols et réservations de places (8081)
├── hotel-service-robuste/   hôtel B : disponibilité par nuit, idempotence (8082)
├── hotel-service-simple/    hôtel A : version simple, pour comparer (8082)
├── paiement-service/        comptes et transactions (8083)
├── docker-compose.yml       lance toute l'application
└── tls/                     génération d'un certificat de démonstration
```

Chaque service est un projet Maven indépendant (`pom.xml`, `src/`, collection Postman dans `postman/`).
