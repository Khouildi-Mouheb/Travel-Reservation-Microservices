# API du service Hôtel, version B (robuste)

documentation de l'API de l'Hôtel B. Contrat : [openapi.yaml](../../hotel-service-robuste/src/main/resources/static/openapi.yaml). Documentation interactive : `http://localhost:8082/swagger-ui.html`. Une « chambre » est un **type** de chambre (avec un `nombreTotal`), pas une chambre physique numérotée.

| Élément | Valeur |
| --- | --- |
| Port, base | 8082, `hotel_db` (tables `chambre`, `reservation_hotel`) |
| Authentification | `X-API-Key` obligatoire (401 sinon) |
| En-têtes | `Idempotency-Key` (obligatoire sur `POST /api/v1/reservations`), `If-None-Match` et `If-Match` (facultatifs, sur une réservation), `X-Correlation-ID`, `X-Simulate-*` (si activé) |

## Routes

| Méthode et URI | Rôle | Statuts | Sûre | Idempotente |
| --- | --- | --- | --- | --- |
| `POST /api/v1/chambres` | Créer | 201 + `Location`, 400 | non | non |
| `GET /api/v1/chambres` | Lister (`type`, `capaciteMin`, `page`, `size`) | 200, 400 | oui | oui |
| `GET /api/v1/chambres/{id}` | Lire | 200, 404 | oui | oui |
| `PUT /api/v1/chambres/{id}` | Remplacer ; refusé si le total passe sous une occupation future | 200, 400, 404, 409 | non | oui |
| `DELETE /api/v1/chambres/{id}` | Supprimer (refusé avec réservations) | 204, 404, 409 | non | oui |
| `GET /api/v1/chambres/{id}/disponibilites?debut&fin` | Réservé et libre **par nuit** | 200, 400, 404 | oui | oui |
| `POST /api/v1/reservations` | Réserver pour des nuits (`EN_ATTENTE`) | 201 + `Location`, **200 (rejeu)**, 400, 404, 409, 422 | non | **oui, grâce à `Idempotency-Key`** |
| `GET /api/v1/reservations`, `GET /api/v1/reservations/{id}` | Lire, filtrer (`chambreId`, `statut`, `cle`) ; `ETag` sur la lecture par `id` | 200, 304, 400, 404 | oui | oui |
| `POST /api/v1/reservations/{id}/confirmations` | Confirmer | 200, 404, 409, 412 | non | oui |
| `POST /api/v1/reservations/{id}/annulations` | Annuler (les nuits se libèrent) | 200, 404, 409, 412 | non | oui |

## Validation

| Champ | Règle |
| --- | --- |
| `type` | texte non vide, 30 caractères au plus |
| `capacite` | entier de 1 à 20 |
| `nombreTotal` | entier de 1 à 1000 |
| `prix` | nombre strictement positif (prix **par nuit et par chambre**), 1 000 000 au plus, 3 décimales au plus |
| `chambreId`, `nombre` | entier ; `nombre` de 1 à 10 |
| `dateDebut`, `dateFin` | `yyyy-MM-dd` ; `dateDebut` pas dans le passé ; `dateFin` après `dateDebut` ; 30 nuits au plus |

`montantTotal = prix × nombre × nombre de nuits`, figé à la création. Une réservation occupe les nuits de `dateDebut` (**incluse**) à `dateFin` (**exclue**).

## Exemples réels (voir [exemples-api.txt](../preuves/exemples-api.txt))

Réserver 2 nuits : `201` avec `Location` et `ETag` ; même requête rejouée : `200`, même `id`

```
$ curl -X POST "http://localhost:18082/api/v1/reservations" -H 'X-API-Key: <CLE_API>' -H 'Content-Type: application/json' -H 'Idempotency-Key: ex-hotel-1798403945' -d '{"chambreId":3,"nombre":1,"dateDebut":"2027-01-26","dateFin":"2027-01-28"}'
HTTP 201
  < Location: /api/v1/reservations/ed15e4c1-bd54-48c8-b9c7-be2e563c0f9d
  < ETag: "ed15e4c1-bd54-48c8-b9c7-be2e563c0f9d-1"
{"id":"ed15e4c1-bd54-48c8-b9c7-be2e563c0f9d","chambreId":3,"nombre":1,"montantTotal":360.000,"statut":"EN_ATTENTE","dateDebut":"2027-01-26","dateFin":"2027-01-28","nuits":2,"creeA":"2026-12-27T20:39:06.098Z","expireA":"2026-12-27T20:49:06.098Z","majA":"2026-12-27T20:39:06.098Z"}
```

Même clé, autres dates : `422`. Une des nuits est déjà prise : `409`

```
{"detail":"Chambre complète la nuit du 2027-01-27","instance":"/api/v1/reservations","status":409,"title":"Conflict"}
```

Réservation **adjacente** (arrivée le jour du départ de la première) : `201`, aucune collision.

Dates dans le passé (règle métier) : `400`

```
{"detail":"La date 'dateDebut' ne peut pas être dans le passé","instance":"/api/v1/reservations","status":400,"title":"Bad Request"}
```

Date illisible (`"dateDebut":"demain"`) : `400` avec la liste `errors`

```
{"detail":"La demande contient des champs invalides","instance":"/api/v1/reservations","status":400,"title":"Bad Request","errors":[{"field":"dateDebut","message":"type ou format invalide"}]}
```

Disponibilité nuit par nuit :

```
$ curl -X GET "http://localhost:18082/api/v1/chambres/3/disponibilites?debut=2027-01-26&fin=2027-01-30" -H 'X-API-Key: <CLE_API>'
HTTP 200
[{"nuit":"2027-01-26","reservees":1,"disponibles":0},{"nuit":"2027-01-27","reservees":1,"disponibles":0},{"nuit":"2027-01-28","reservees":1,"disponibles":0},{"nuit":"2027-01-29","reservees":1,"disponibles":0}]
```

Supprimer une chambre qui a des réservations : `409` « La chambre a des réservations liées ».

## Erreurs

| Situation | Statut |
| --- | --- |
| Clé d'API absente ou fausse | 401 + `WWW-Authenticate: ApiKey` |
| Champ invalide | 400 avec la liste `errors` |
| Dates incohérentes, clé d'idempotence absente | 400 |
| Chambre ou réservation inconnue | 404 |
| Nuit complète ; confirmer une réservation expirée ou annulée ; modifier ou supprimer en cassant des réservations | 409 |
| `If-Match` périmé | 412 |
| Même clé avec une demande différente | 422 |
| Mauvais `Content-Type` / `Accept` | 415 / 406 |
| Panne simulée | 500, 503 (+ `Retry-After`) ou 504 |

## Comportement dans le temps et concurrence

- Une réservation `EN_ATTENTE` expire après `HOTEL_TTL_SECONDS` (600 s). `ExpirationTask` la passe à `EXPIREE` ; une réservation expirée ne compte plus dans l'occupation, même avant le passage de la tâche.
- Il n'y a **pas** de colonne `nombre_dispo` : l'occupation d'une nuit est la somme des réservations `CONFIRMEE` ou `EN_ATTENTE` non expirées. `POST /api/v1/reservations` verrouille la ligne de la chambre (`ChambreRepository.verrouiller`), donc deux demandes simultanées pour la dernière chambre ne passent pas toutes les deux (test `deuxDemandesSimultaneesPourLaDerniereChambre`).
