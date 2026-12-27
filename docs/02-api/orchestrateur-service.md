# API du service Orchestrateur

Seul service que le client appelle. Contrat : [openapi.yaml](../../orchestrateur-service/src/main/resources/static/openapi.yaml). Swagger UI : `http://localhost:8080/swagger-ui.html` (bouton **Authorize** avec un jeton).

| Élément | Valeur |
| --- | --- |
| Port, base | 8080, PostgreSQL `orchestrateur_db` (tables `sejour`, `etape_sejour`) |
| Authentification | jeton JWT `Authorization: Bearer <jeton>` ; `POST /auth/token` et `GET /sante` sont publics |
| Rôles | `CLIENT` (ses propres séjours), `ADMIN` (tous les séjours et les métriques, mais ne réserve pas) |
| En-têtes | `Idempotency-Key` (obligatoire sur `POST /sejours`, 90 caractères au plus), `X-Correlation-ID` (repris, renvoyé et transmis aux services) |

## Routes

| Méthode et URI | Rôle | Statuts |
| --- | --- | --- |
| `POST /auth/token` | Obtenir un jeton `{clientId, clientSecret}` | 200, 400, 401, 415 |
| `POST /sejours` | Réserver un séjour (`CLIENT`) | 201 confirmé, 200 rejeu, 202 à terminer, 400, 401, 403, 409 refus métier, 415, 422, 503 |
| `GET /sejours` | Lister ses séjours, du plus récent au plus ancien (`statut`, `page`, `size`) | 200, 400, 401 |
| `GET /sejours/{id}` | Lire un séjour | 200, 401, 403, 404 |
| `GET /sejours/{id}/journal` | Étapes dans l'ordre, avec durée et tentatives | 200, 401, 403, 404 |
| `POST /sejours/{id}/annulations` | Annuler un séjour confirmé | 200, 202, 401, 403, 404, 409 |
| `GET /sante` | Joignabilité et disjoncteur de chaque service | 200 |
| `GET /metriques` | Mesures par statut et par étape (`ADMIN`) | 200, 401, 403 |

## Corps de `POST /sejours`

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

Chaque appel à un service ajoute une ligne dans `etape_sejour` (résultat, tentatives, durée). `GET /metriques` les résume. Extrait réel ([orchestrateur.txt](../preuves/orchestrateur.txt)) :

```json
{"sejours": [{"statut": "ECHEC", "cause": "SOLDE_INSUFFISANT", "nombre": 1, "dureeMoyenneMs": 268}],
 "etapes": [{"etape": "HOTEL_RESERVER", "appels": 6, "succes": 4, "refus": 0, "pannes": 2,
             "tentatives": 9, "dureeMoyenneMs": 1004, "dureeMaxMs": 3606}]}
```

`dureeMoyenneMs` d'un séjour va de sa création à son premier état final, reprise comprise.
