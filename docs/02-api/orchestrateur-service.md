# API du service Orchestrateur

documentation de l'API publique de l'application (le seul service que le client appelle). Contrat : [openapi.yaml](../../orchestrateur-service/src/main/resources/static/openapi.yaml). Swagger UI : `http://localhost:8080/swagger-ui.html` (bouton **Authorize** avec un jeton).

| Élément | Valeur |
| --- | --- |
| Port, base | 8080, `orchestrateur_db` (tables `sejour`, `etape_sejour`) |
| Authentification | **jeton JWT** `Authorization: Bearer <jeton>` sur `/sejours/**` ; `POST /auth/token` et `GET /sante` sont publics |
| Rôles | `CLIENT` (ses propres séjours), `ADMIN` (lecture de tous les séjours, ne crée pas) |
| En-têtes | `Idempotency-Key` (obligatoire sur `POST /sejours`, 90 caractères au plus), `X-Correlation-ID` (repris, renvoyé et transmis aux services) |
| Appels sortants | `X-API-Key` (clé de service) vers Vol, Hôtel et Paiement |

## Routes

| Méthode et URI | Rôle | Statuts | Sûre | Idempotente |
| --- | --- | --- | --- | --- |
| `POST /auth/token` | Obtenir un jeton `{clientId, clientSecret}` | 200, 400, 401, 415, **429** | non | non |
| `POST /sejours` | Réserver un séjour (rôle `CLIENT`) | **201** CONFIRME, **200** (rejeu), **202** (EN_COURS, A_VERIFIER, COMPENSATION_INCOMPLETE), 400, 401, **403** (admin), **409** (refus métier), 415, **422**, **503** | non | **oui, grâce à `Idempotency-Key`** |
| `GET /sejours` | Lister ses séjours (filtres `statut`, `page`, `size` ; `clientId` pour un admin) | 200, 400, 401 | oui | oui |
| `GET /sejours/{id}` | Lire un séjour | 200, 401, 403, 404 | oui | oui |
| `GET /sejours/{id}/journal` | Étapes dans l'ordre d'exécution | 200, 401, 403, 404 | oui | oui |
| `POST /sejours/{id}/annulations` | Annuler un séjour confirmé | 200 (aussi si déjà annulé), 202, 401, 403, 404, 409 | non | oui |
| `GET /sante` | Joignabilité et état du disjoncteur de chaque service | 200 | oui | oui |

## Corps de `POST /sejours`

```json
{"volId": 1, "nombrePlaces": 1, "chambreId": 1, "nombreChambres": 1,
 "dateDebut": "2027-01-26", "dateFin": "2027-01-28", "compteNumero": "RICHE-1798368178"}
```

| Champ | Règle |
| --- | --- |
| `volId`, `chambreId` | entiers positifs |
| `nombrePlaces`, `nombreChambres` | entiers de 1 à 10 |
| `dateDebut`, `dateFin` | `yyyy-MM-dd`, `dateFin` après `dateDebut` ; `dateDebut` doit être le jour du départ du vol, sinon 409 `DATES_INCOHERENTES` |
| `compteNumero` | 1 à 20 caractères `A-Z a-z 0-9 -` |
| `Idempotency-Key` | obligatoire, 90 caractères au plus |

## Exemples réels (voir [scenarios.txt](../preuves/scenarios.txt)). Les jetons sont masqués.

Obtenir un jeton : `200`, `Cache-Control: no-store`

```
$ curl -X POST $ORCH/auth/token -H "Content-Type: application/json" -d '{"clientId":"client-demo","clientSecret":"Demo-Client-1"}'
{"token_type":"Bearer","expires_in":900,"access_token":"<JETON-MASQUE>"}
```

Séjour nominal : `201`, `Location: /sejours/3ed9a5d9-...`

```
{"cause":null,"chambreId":1,"cleIdempotence":"nominal-1798368178","clientId":"client-demo","compteNumero":"RICHE-1798368178","creeA":"2026-12-27T10:43:00.619Z","dateDebut":"2027-01-26","dateFin":"2027-01-28","id":"3ed9a5d9-db90-472d-a689-9624bbed3509","majA":"2026-12-27T10:43:01.393Z","montantTotal":450.500,"nombreChambres":1,"nombrePlaces":1,"resaHotelId":"d8ae83cf-5046-447d-95cf-3e9463e5c70e","resaVolId":"f6d93535-cd56-423b-9f5c-4e9a529cf7c0","statut":"CONFIRME","tentativesReprise":0,"transactionId":"a2cf5831-e137-4e34-a568-4687eacb26c8","volId":1}
```

Même requête avec la même clé : `200`, même `id`. Même clé avec `nombrePlaces` différent : `422`.

Refus métier : `409` en `application/problem+json`, avec les propriétés `cause` et `sejourId`

```
{"detail":"Plus assez de places disponibles","instance":"/sejours","status":409,"title":"Séjour en échec : VOL_COMPLET","cause":"VOL_COMPLET","sejourId":"43465eec-c732-434c-ae05-d7223ebd5cfb"}
{"detail":"Chambre complète la nuit du 2027-01-26","instance":"/sejours","status":409,"title":"Séjour en échec : CHAMBRE_COMPLETE","cause":"CHAMBRE_COMPLETE","sejourId":"624489b2-..."}
{"detail":"Solde insuffisant","instance":"/sejours","status":409,"title":"Séjour en échec : SOLDE_INSUFFISANT","cause":"SOLDE_INSUFFISANT","sejourId":"e282976a-afd5-426b-a5ef-31b4234a05d8"}
```

Service indisponible (hôtel arrêté) : `503` avec `Retry-After: 5` ; une fois le disjoncteur ouvert, la réponse est immédiate

```
{"detail":"Disjoncteur ouvert pour le service hotel","instance":"/sejours","status":503,"title":"Séjour en échec : SERVICE_INDISPONIBLE","cause":"SERVICE_INDISPONIBLE","sejourId":"580163f3-b34e-4049-94e0-44ac74e05aa0"}
```

Sécurité :

| Requête | Réponse |
| --- | --- |
| `GET /sejours` sans jeton | `401`, `WWW-Authenticate: Bearer`, « Authentification requise » |
| `GET /sejours` avec un jeton falsifié | `401`, `WWW-Authenticate: Bearer error="invalid_token"`, « Jeton invalide ou expiré » |
| `POST /auth/token` avec un mauvais secret ou un client inconnu | `401` « Identifiants invalides » (même réponse) |
| 6 mauvais secrets de suite | les 5 premiers : `401`, le 6e : `429` avec `Retry-After: 59` |
| `client-autre` lit le séjour de `client-demo` | `403` « Ce séjour appartient à un autre client » |
| `admin-demo` essaie de créer un séjour | `403` « Un administrateur ne peut pas créer de séjour » |
| `admin-demo` lit le séjour d'un client | `200` |

## États d'un séjour

`EN_COURS`, `CONFIRME`, `ECHEC` (avec `cause` : `VOL_COMPLET`, `CHAMBRE_COMPLETE`, `DATES_INCOHERENTES`, `RESSOURCE_INTROUVABLE`, `SOLDE_INSUFFISANT`, `RESERVATION_EXPIREE`, `SERVICE_INDISPONIBLE`), `A_VERIFIER` (résultat du paiement inconnu), `COMPENSATION_INCOMPLETE` (une annulation attend la reprise), `ANNULE` (cause `ANNULATION_CLIENT`). Diagramme dans [01-architecture.md](../01-architecture.md).

## Correspondance des erreurs des services distants

| Réponse d'un service | Séjour |
| --- | --- |
| 409 du Vol | `ECHEC` cause `VOL_COMPLET` |
| 409 de l'Hôtel | `ECHEC` cause `CHAMBRE_COMPLETE` |
| 409 du Paiement (solde) | `ECHEC` cause `SOLDE_INSUFFISANT` |
| 404 d'un service | `ECHEC` cause `RESSOURCE_INTROUVABLE` |
| 400 de l'Hôtel | `ECHEC` cause `DATES_INCOHERENTES` ; tout autre 400 : `RESSOURCE_INTROUVABLE` |
| Timeout, connexion refusée, 502/503/504 après 3 tentatives, disjoncteur ouvert | `ECHEC` cause `SERVICE_INDISPONIBLE` (réservations annulées) ; pour le **paiement** : `A_VERIFIER` (202) |
