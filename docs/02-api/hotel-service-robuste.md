# API du service Hôtel, version B (robuste)

documentation de l'API de l'Hôtel B. Contrat : [openapi.yaml](../../hotel-service-robuste/src/main/resources/static/openapi.yaml). Documentation interactive : `http://localhost:8082/swagger-ui.html`. Une « chambre » est un **type** de chambre (avec un `nombreTotal`), pas une chambre physique numérotée.

| Élément | Valeur |
| --- | --- |
| Port, base | 8082, `hotel_db` (tables `chambre`, `reservation_hotel`) |
| Authentification | `X-API-Key` obligatoire (401 sinon) |
| En-têtes | `Idempotency-Key` (obligatoire sur `POST /reservations`), `X-Correlation-ID`, `X-Simulate-*` (si activé) |

## Routes

| Méthode et URI | Rôle | Statuts | Sûre | Idempotente |
| --- | --- | --- | --- | --- |
| `POST /chambres` | Créer | 201 + `Location`, 400 | non | non |
| `GET /chambres` | Lister (`type`, `capaciteMin`, `page`, `size`) | 200, 400 | oui | oui |
| `GET /chambres/{id}` | Lire | 200, 404 | oui | oui |
| `PUT /chambres/{id}` | Remplacer ; refusé si le total passe sous une occupation future | 200, 400, 404, 409 | non | oui |
| `DELETE /chambres/{id}` | Supprimer (refusé avec réservations) | 204, 404, 409 | non | oui |
| `GET /chambres/{id}/disponibilites?debut&fin` | Réservé et libre **par nuit** | 200, 400, 404 | oui | oui |
| `POST /reservations` | Réserver pour des nuits (`EN_ATTENTE`) | 201 + `Location`, **200 (rejeu)**, 400, 404, 409, 422 | non | **oui, grâce à `Idempotency-Key`** |
| `GET /reservations`, `GET /reservations/{id}` | Lire, filtrer (`chambreId`, `statut`, `cle`) | 200, 400, 404 | oui | oui |
| `POST /reservations/{id}/confirmations` | Confirmer | 200, 404, 409 | non | oui |
| `POST /reservations/{id}/annulations` | Annuler (les nuits se libèrent) | 200, 404, 409 | non | oui |

## Validation

| Champ | Règle |
| --- | --- |
| `type` | texte non vide, 30 caractères au plus |
| `capacite` | entier de 1 à 20 |
| `nombreTotal` | entier de 1 à 1000 |
| `prix` | nombre strictement positif (prix **par nuit et par chambre**), 3 décimales au plus |
| `chambreId`, `nombre` | entier ; `nombre` de 1 à 10 |
| `dateDebut`, `dateFin` | `yyyy-MM-dd` ; `dateDebut` pas dans le passé ; `dateFin` après `dateDebut` ; 30 nuits au plus |

`montantTotal = prix × nombre × nombre de nuits`, figé à la création. Une réservation occupe les nuits de `dateDebut` (**incluse**) à `dateFin` (**exclue**).

## Exemples réels (voir [exemples-api.txt](../preuves/exemples-api.txt))

Réserver 2 nuits : `201` ; même requête rejouée : `200`, même `id`

```
$ curl -X POST $HOTEL/reservations -H "X-API-Key: <CLE_API>" -H "Content-Type: application/json" -H "Idempotency-Key: ex-hotel-1798368566" \
    -d '{"chambreId":5,"nombre":1,"dateDebut":"2027-01-26","dateFin":"2027-01-28"}'
{"chambreId":5,"creeA":"2026-12-27T10:49:26.864Z","dateDebut":"2027-01-26","dateFin":"2027-01-28","expireA":"2026-12-27T10:59:26.864Z","id":"263d7099-6607-4615-aae8-428c9f594e20","majA":"2026-12-27T10:49:26.864Z","montantTotal":360.000,"nombre":1,"nuits":2,"statut":"EN_ATTENTE"}
```

Même clé, autres dates : `422`. Nuit déjà prise (`2027-01-27` → `2027-01-29`) : `409`

```
{"detail":"Chambre complète la nuit du 2027-01-27","instance":"/reservations","status":409,"title":"Conflict"}
```

Réservation **adjacente** (arrivée le 28, jour du départ de la première) : `201`, aucune collision.

Dates dans le passé : `400`

```
{"detail":"La date 'dateDebut' ne peut pas être dans le passé","instance":"/reservations","status":400,"title":"Bad Request"}
```

Disponibilité nuit par nuit (`GET /chambres/5/disponibilites?debut=2027-01-26&fin=2027-01-30`) :

```
[{"nuit":"2027-01-26","reservees":1,"disponibles":0},{"nuit":"2027-01-27","reservees":1,"disponibles":0},{"nuit":"2027-01-28","reservees":1,"disponibles":0},{"nuit":"2027-01-29","reservees":1,"disponibles":0}]
```

Supprimer une chambre qui a des réservations : `409` « La chambre a des réservations liées ».

## Erreurs

| Situation | Statut |
| --- | --- |
| Clé d'API absente ou fausse | 401 + `WWW-Authenticate: ApiKey` |
| Champ invalide, dates invalides, clé d'idempotence absente | 400 |
| Chambre ou réservation inconnue | 404 |
| Nuit complète ; confirmer une réservation expirée ou annulée ; modifier ou supprimer en cassant des réservations | 409 |
| Même clé avec une demande différente | 422 |
| Mauvais `Content-Type` / `Accept` | 415 / 406 |
| Panne simulée | 500, 503 (+ `Retry-After`) ou 504 |

## Comportement dans le temps et concurrence

- Une réservation `EN_ATTENTE` expire après `HOTEL_TTL_SECONDS` (600 s). `ExpirationTask` la passe à `EXPIREE` ; une réservation expirée ne compte plus dans l'occupation, même avant le passage de la tâche.
- Il n'y a **pas** de colonne `nombre_dispo` : l'occupation d'une nuit est la somme des réservations `CONFIRMEE` ou `EN_ATTENTE` non expirées. `POST /reservations` verrouille la ligne de la chambre (`ChambreRepository.verrouiller`), donc deux demandes simultanées pour la dernière chambre ne passent pas toutes les deux (test `deuxDemandesSimultaneesPourLaDerniereChambre`).
