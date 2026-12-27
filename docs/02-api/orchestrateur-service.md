# API du service Orchestrateur

Seul service que le client appelle. Contrat : [openapi.yaml](../../orchestrateur-service/src/main/resources/static/openapi.yaml). Swagger UI : `http://localhost:8080/swagger-ui.html` (bouton **Authorize** avec un jeton).

| Élément | Valeur |
| --- | --- |
| Port, base | 8080, PostgreSQL `orchestrateur_db` (tables `sejour`, `etape_sejour`) |
| Authentification | jeton JWT `Authorization: Bearer <jeton>` ; `POST /api/v1/auth/token` et `GET /sante` sont publics |
| Rôles | `CLIENT` (ses propres séjours), `ADMIN` (tous les séjours et les métriques, mais ne réserve pas) |
| En-têtes | `Idempotency-Key` (obligatoire sur `POST /api/v1/sejours`, 90 caractères au plus), `X-Correlation-ID` (repris, renvoyé et transmis aux services), `traceparent` (repris et transmis), `If-None-Match` et `If-Match` (facultatifs) |

## Routes

| Méthode et URI | Rôle | Statuts |
| --- | --- | --- |
| `POST /api/v1/auth/token` | Obtenir un jeton `{clientId, clientSecret}` | 200, 400, 401, 415 |
| `POST /api/v1/sejours` | Réserver un séjour (`CLIENT`) | 201 confirmé, 200 rejeu, 202 à terminer, 400, 401, 403, 409 refus métier, 415, 422, 503 |
| `GET /api/v1/sejours` | Lister ses séjours, du plus récent au plus ancien (`statut`, `page`, `size`) | 200, 400, 401 |
| `GET /api/v1/sejours/{id}` | Lire un séjour (`ETag`) | 200, 304, 401, 403, 404 |
| `GET /api/v1/sejours/{id}/journal` | Étapes dans l'ordre, avec durée et tentatives | 200, 401, 403, 404 |
| `POST /api/v1/sejours/{id}/annulations` | Annuler un séjour confirmé (`If-Match` facultatif) | 200, 202, 401, 403, 404, 409, 412 |
| `GET /sante` | Joignabilité et disjoncteur de chaque service | 200 |
| `GET /api/v1/metriques` | Mesures par statut et par étape (`ADMIN`) | 200, 401, 403 |

## Corps de `POST /api/v1/sejours`

```json
{"volId": 1, "nombrePlaces": 1, "chambreId": 1, "nombreChambres": 1,
 "dateDebut": "2027-01-26", "dateFin": "2027-01-28", "compteNumero": "C-001"}
```

| Champ | Règle |
| --- | --- |
| `volId`, `chambreId` | entiers positifs |
| `nombrePlaces`, `nombreChambres` | entiers de 1 à 10 |
| `dateDebut`, `dateFin` | `yyyy-MM-dd`, `dateFin` après `dateDebut` ; `dateDebut` est le jour de départ du vol, sinon 409 |
| `compteNumero` | 1 à 20 caractères `A-Z a-z 0-9 -` |

Corps incomplet : `400`, tous les champs fautifs d'un coup ([validation.txt](../preuves/validation.txt))

```
{"volId":1,"nombrePlaces":11}
HTTP 400
{"detail":"La demande contient des champs invalides","instance":"/api/v1/sejours","status":400,"title":"Bad Request","errors":[{"field":"chambreId","message":"ne doit pas être nul"},{"field":"compteNumero","message":"ne doit pas être vide"},{"field":"dateDebut","message":"ne doit pas être nul"},{"field":"dateFin","message":"ne doit pas être nul"},{"field":"nombreChambres","message":"ne doit pas être nul"},{"field":"nombrePlaces","message":"doit être inférieur ou égal à 10"}]}
```

Même clé et même demande : 200, le séjour existant. Même clé et autre demande : 422. La clé est propre à chaque client.

## États d'un séjour

| Statut | Sens |
| --- | --- |
| `EN_COURS` | Réservation en cours, ou confirmation à refaire |
| `CONFIRME` | Tout est réservé et payé |
| `A_VERIFIER` | Le paiement n'a pas répondu ; la reprise renverra le même débit |
| `COMPENSATION_INCOMPLETE` | Des annulations restent à faire ; la reprise les terminera |
| `ECHEC` | Refusé et tout est annulé (voir `cause`) |
| `ANNULE` | Annulé par le client |

## Causes d'échec

| Réponse d'un service | Cause | Statut HTTP |
| --- | --- | --- |
| 409 du Vol | `VOL_COMPLET` | 409 |
| 409 de l'Hôtel | `CHAMBRE_COMPLETE` | 409 |
| 409 du Paiement | `SOLDE_INSUFFISANT` | 409 |
| 409 à la confirmation | `RESERVATION_EXPIREE` | 409 |
| 404 | `RESSOURCE_INTROUVABLE` | 409 |
| Autre date de départ, ou 400 de l'Hôtel | `DATES_INCOHERENTES` | 409 |
| Pas de réponse, 5xx, 401, 403 ou 429 | `SERVICE_INDISPONIBLE` | 503 (`Retry-After: 5`) |

## Métriques

Chaque appel à un service ajoute une ligne dans `etape_sejour` (résultat, tentatives, durée). `GET /api/v1/metriques` les résume. Extrait réel ([orchestrateur.txt](../preuves/orchestrateur.txt)) :

```json
{"sejours": [{"statut": "ECHEC", "cause": "SOLDE_INSUFFISANT", "nombre": 1, "dureeMoyenneMs": 202}],
 "etapes": [{"etape": "HOTEL_RESERVER", "appels": 10, "succes": 8, "refus": 0, "pannes": 2, "tentatives": 13, "dureeMoyenneMs": 606, "dureeMaxMs": 3615}]}
```

`dureeMoyenneMs` d'un séjour va de sa création à son premier état final, reprise comprise.
