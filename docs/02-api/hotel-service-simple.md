# API du service Hôtel, version A (simple)

documentation de l'Hôtel A. Contrat : [openapi.yaml](../../hotel-service-simple/src/main/resources/static/openapi.yaml). Swagger UI : `http://localhost:8082/swagger-ui.html` (quand A est lancé à la place de B).

**Même contrat que la version B** (mêmes routes de chambres et de réservations, mêmes champs JSON, mêmes statuts de succès), avec des garanties volontairement réduites. Le même orchestrateur fonctionne avec l'une ou l'autre. Port 8082, base `hotel_simple_db` (distincte de `hotel_db`, car les deux versions n'ont pas les mêmes colonnes).

## Différences avec la version B

| Sujet | Version A | Version B |
| --- | --- | --- |
| Disponibilité | un **compteur** `nombreDispo` (`UPDATE ... WHERE nombre_dispo >= :n`), indifférent aux dates | calcul **nuit par nuit** avec verrou de ligne |
| `Idempotency-Key` | **facultative**, seulement enregistrée, jamais comparée : rejouer la même clé crée une **seconde** réservation | obligatoire, unique, avec empreinte (rejeu 200, autre demande 422) |
| Statut 422 | n'existe pas | clé réutilisée avec une autre demande |
| Expiration | aucune : `expireA` vaut toujours `null`, pas de statut `EXPIREE` | 600 s puis `EXPIREE`, stock rendu |
| `GET /api/v1/chambres/{id}/disponibilites` | absente | présente |
| Simulation de pannes (`X-Simulate-*`) | absente | présente |
| Corrélation (`X-Correlation-ID`) | absente | présente |
| `ETag`, `If-None-Match`, `If-Match` | absents : pas de 304 ni de 412 | présents sur les réservations |
| `PUT` d'une chambre | le compteur suit la différence du total ; 409 s'il devenait négatif | 409 si le total passe sous l'occupation d'une nuit future |

## Exemple réel du rejeu non protégé ([scenarios.txt](../preuves/scenarios.txt), scénario (k))

La **même** clé `rejeu-hotel-A-…` envoyée deux fois donne **deux** réservations et décrémente le stock deux fois :

```
POST /api/v1/reservations  (Idempotency-Key: rejeu-hotel-A-1798404134)  -> 201  id 18ff8a19-3fa9-4461-bb11-d50a97782b4f
POST /api/v1/reservations  (Idempotency-Key: rejeu-hotel-A-1798404134)  -> 201  id b3f21b70-57c2-4ef3-a9be-88f45b01fc3a
GET  /api/v1/chambres/1  -> "nombreDispo":3   (5 au départ, 2 chambres retenues)
```

Avec l'Hôtel B, la même expérience donne `201` puis `200` avec le même `id` (voir [hotel-service-robuste.md](hotel-service-robuste.md)).

## Routes

| Méthode et URI | Statuts |
| --- | --- |
| `POST /api/v1/chambres`, `GET /api/v1/chambres`, `GET /api/v1/chambres/{id}`, `PUT /api/v1/chambres/{id}`, `DELETE /api/v1/chambres/{id}` | 201, 200, 204, 400, 404, 409 |
| `POST /api/v1/reservations` | 201, 400, 404, 409 |
| `GET /api/v1/reservations`, `GET /api/v1/reservations/{id}` | 200, 400, 404 |
| `POST /api/v1/reservations/{id}/confirmations` | 200 (aussi si déjà confirmée), 404, 409 (réservation annulée) |
| `POST /api/v1/reservations/{id}/annulations` | 200 (aussi si déjà annulée, sans second rendu du stock), 404 |

Validation et sécurité : identiques à la version B (`X-API-Key` obligatoire, mêmes bornes, mêmes règles de dates, mêmes erreurs `application/problem+json` avec `errors`).

## Limites volontaires (à présenter comme des choix de conception)

Le rejeu décrémente deux fois ; une chambre est « complète » pour toutes les dates dès que le compteur tombe à 0 ; rien n'expire donc une réservation `EN_ATTENTE` abandonnée retient son stock indéfiniment. Avec l'Hôtel A, une nouvelle tentative de l'orchestrateur après un timeout peut donc réserver deux fois : c'est précisément ce que la comparaison avec B met en évidence.
