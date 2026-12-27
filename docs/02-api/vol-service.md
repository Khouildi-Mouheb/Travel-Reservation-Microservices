# API du service Vol

documentation de l'API du service Vol. Contrat formel : [openapi.yaml](../../vol-service/src/main/resources/static/openapi.yaml). Documentation interactive : `http://localhost:8081/swagger-ui.html`.

| Élément | Valeur |
| --- | --- |
| Port, base | 8081, `vol_db` (tables `vol`, `reservation_vol`) |
| Authentification | en-tête `X-API-Key` obligatoire (401 sinon) |
| Types de contenu | `application/json` en entrée et en sortie ; erreurs en `application/problem+json` |
| En-têtes | `Idempotency-Key` (obligatoire sur `POST /api/v1/reservations`), `X-Correlation-ID` (facultatif, repris et renvoyé), `If-None-Match` et `If-Match` (facultatifs, sur une réservation), `X-Simulate-Delay-Ms` et `X-Simulate-Status` (si la simulation est activée) |

## Routes

| Méthode et URI | Rôle | Statuts | Sûre | Idempotente |
| --- | --- | --- | --- | --- |
| `POST /api/v1/vols` | Créer un vol | 201 + `Location`, 400 | non | non |
| `GET /api/v1/vols` | Lister (`depart`, `arrivee`, `page`, `size`) ; `X-Total-Count` | 200, 400 | oui | oui |
| `GET /api/v1/vols/{id}` | Lire | 200, 404 | oui | oui |
| `PUT /api/v1/vols/{id}` | Remplacer ; `nombreDispo` varie de la différence du total | 200, 400, 404, 409 | non | oui |
| `DELETE /api/v1/vols/{id}` | Supprimer (refusé s'il a des réservations) | 204, 404, 409 | non | oui |
| `POST /api/v1/reservations` | Réserver des places (`EN_ATTENTE`) | 201 + `Location`, **200 (rejeu)**, 400, 404, 409, 422 | non | **oui, grâce à `Idempotency-Key`** |
| `GET /api/v1/reservations` | Lister (`volId`, `statut`, `cle`, `page`, `size`) | 200, 400 | oui | oui |
| `GET /api/v1/reservations/{id}` | Lire | 200 + `ETag`, 304, 404 | oui | oui |
| `POST /api/v1/reservations/{id}/confirmations` | Confirmer | 200 (aussi si déjà confirmée), 404, 409, 412 | non | oui |
| `POST /api/v1/reservations/{id}/annulations` | Annuler et rendre les places | 200 (aussi si déjà annulée), 404, 409, 412 | non | oui |

`POST .../annulations` plutôt qu'un `DELETE` : la réservation reste consultable avec son statut `ANNULEE`. Le filtre `cle` de `GET /api/v1/reservations` permet à l'orchestrateur de retrouver une réservation dont la réponse s'est perdue.

## Validation

| Champ | Règle |
| --- | --- |
| `numeroVol` | texte non vide, 10 caractères au plus |
| `depart`, `arrivee` | texte non vide, 50 caractères au plus, différents |
| `dateDepart` | date-heure ISO-8601, convertie en UTC |
| `nombreTotal` | entier de 1 à 1000 |
| `prix` | nombre (pas du texte) strictement positif, 1 000 000 au plus, 3 décimales au plus |
| `volId` (réservation) | entier positif, vol existant |
| `nombre` (réservation) | entier de 1 à 10 |
| `Idempotency-Key` | obligatoire, 100 caractères au plus |

## Exemples réels (exécutés, voir [exemples-api.txt](../preuves/exemples-api.txt))

Créer un vol : `201` avec `Location`

```
$ curl -X POST "http://localhost:18081/api/v1/vols" -H 'X-API-Key: <CLE_API>' -H 'Content-Type: application/json' -d '{"numeroVol":"EX945","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-01-26T08:30:00.000Z","nombreTotal":2,"prix":250.5}'
HTTP 201
  < Location: /api/v1/vols/3
{"id":3,"numeroVol":"EX945","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-01-26T08:30:00.000Z","nombreTotal":2,"nombreDispo":2,"prix":250.500}
```

Réserver une place : `201` avec `Location` et `ETag` ; **même requête rejouée : `200` avec le même `id`, stock inchangé**

```
$ curl -X POST "http://localhost:18081/api/v1/reservations" -H 'X-API-Key: <CLE_API>' -H 'Content-Type: application/json' -H 'Idempotency-Key: ex-vol-1798403945' -d '{"volId":3,"nombre":1}'
HTTP 201
  < Location: /api/v1/reservations/fbf71f0d-f0a4-4b8c-89f7-ee8bdb75a4ca
  < ETag: "fbf71f0d-f0a4-4b8c-89f7-ee8bdb75a4ca-1"
{"id":"fbf71f0d-f0a4-4b8c-89f7-ee8bdb75a4ca","volId":3,"nombre":1,"montantTotal":250.500,"statut":"EN_ATTENTE","creeA":"2026-12-27T20:39:05.910Z","expireA":"2026-12-27T20:49:05.910Z","majA":"2026-12-27T20:39:05.910Z"}
```

Même clé avec `"nombre":2` : `422`

```
{"detail":"Clé déjà utilisée avec une autre demande","instance":"/api/v1/reservations","status":422,"title":"Unprocessable Content"}
```

Plus de places (`"nombre":5`) : `409`

```
{"detail":"Plus assez de places disponibles","instance":"/api/v1/reservations","status":409,"title":"Conflict"}
```

Champ invalide (`"nombre":0`) : `400` avec la liste `errors`

```
{"detail":"La demande contient des champs invalides","instance":"/api/v1/reservations","status":400,"title":"Bad Request","errors":[{"field":"nombre","message":"doit être supérieur ou égal à 1"}]}
```

Sans `Idempotency-Key` : `400`

```
{"detail":"L'en-tête Idempotency-Key est obligatoire","instance":"/api/v1/reservations","status":400,"title":"Bad Request"}
```

`304` et `412` : voir [etag.txt](../preuves/etag.txt).

## Erreurs

| Situation | Statut | Message (extrait) |
| --- | --- | --- |
| Clé d'API absente ou fausse | 401 + `WWW-Authenticate: ApiKey` | Clé d'API absente ou invalide |
| Corps de mauvais type, champ manquant ou hors limites, JSON mal formé, clé absente | 400 | liste `errors` : champ et message |
| Corps qui n'est pas du JSON | 415 | |
| `Accept` impossible | 406 | |
| Vol ou réservation inconnus | 404 | Vol 10 introuvable |
| Plus de places ; confirmer une réservation expirée ou annulée ; supprimer un vol réservé | 409 | Plus assez de places disponibles |
| Même clé, demande différente | 422 | Clé déjà utilisée avec une autre demande |
| `If-Match` périmé | 412 | La ressource a été modifiée |
| Panne simulée (`X-Simulate-Status`) | 500, 503 (avec `Retry-After: 2`) ou 504 | |

## Comportement dans le temps

Une réservation `EN_ATTENTE` expire après `VOL_TTL_SECONDS` (600 s par défaut) : une tâche planifiée (`ExpirationTask`, toutes les 30 s) la passe à `EXPIREE` et rend les places **une seule fois**.
