# API du service Paiement

documentation de l'API du Paiement. Contrat : [openapi.yaml](../../paiement-service/src/main/resources/static/openapi.yaml). Swagger UI : `http://localhost:8083/swagger-ui.html`.

| Élément | Valeur |
| --- | --- |
| Port, base | 8083, `paiement_db` (tables `compte`, `transaction_paiement`) |
| Authentification | `X-API-Key` obligatoire |
| En-têtes | `Idempotency-Key` (obligatoire sur débit et crédit), `If-None-Match` et `If-Match` (facultatifs, sur un compte), `X-Correlation-ID`, `X-Simulate-*` (si activé) |

## Routes

| Méthode et URI | Rôle | Statuts | Sûre | Idempotente |
| --- | --- | --- | --- | --- |
| `POST /api/v1/comptes` | Créer `{numero, solde}` | 201 + `Location`, 400, 409 (existe déjà) | non | non |
| `GET /api/v1/comptes`, `GET /api/v1/comptes/{numero}` | Lister, lire ; `ETag` sur la lecture d'un compte | 200, 304, 400, 404 | oui | oui |
| `PUT /api/v1/comptes/{numero}` | Remplacer le solde (crée une transaction `AJUSTEMENT`) ; `If-Match` facultatif | 200, 400, 404, 412 | non | oui (même solde : aucune transaction) |
| `DELETE /api/v1/comptes/{numero}` | Supprimer (refusé s'il a des transactions) | 204, 404, 409 | non | oui |
| `POST /api/v1/comptes/{numero}/debits` | Débiter `{montant}` | 201 + `Location`, **200 (rejeu)**, 400, 404, **409 (solde insuffisant)**, 422 | non | **oui, grâce à `Idempotency-Key`** |
| `POST /api/v1/comptes/{numero}/credits` | Créditer | 201, 200 (rejeu), 400, 404, 422 | non | oui, grâce à la clé |
| `GET /api/v1/transactions`, `GET /api/v1/transactions/{id}` | Journal, filtres `compteNumero`, `type`, `statut`, `cle` | 200, 400, 404 | oui | oui |
| `POST /api/v1/transactions/{id}/annulations` | Opération inverse | 200 (aussi si déjà annulée), 404, 409 | non | oui |

`debits`, `credits` et `annulations` sont des sous-ressources (pas de verbe dans l'URI). Une transaction annulée garde sa ligne avec le statut `ANNULEE`.

## Validation

| Champ | Règle |
| --- | --- |
| `numero` | 1 à 20 caractères parmi `A-Z a-z 0-9 -` |
| `solde` | nombre ≥ 0, 3 décimales au plus, 1 000 000 000 au plus |
| `montant` | nombre (pas du texte) strictement positif, 3 décimales au plus, 1 000 000 au plus ; `PAIEMENT_MONTANT_MAX` permet seulement de baisser ce plafond |

## Exemples réels (voir [exemples-api.txt](../preuves/exemples-api.txt))

Débit de 30 sur un solde de 100 : `201` avec `Location`

```
$ curl -X POST "http://localhost:18083/api/v1/comptes/EX-1798403945/debits" -H 'X-API-Key: <CLE_API>' -H 'Content-Type: application/json' -H 'Idempotency-Key: ex-pay-1798403945' -d '{"montant":30}'
HTTP 201
  < Location: /api/v1/transactions/04ffef51-1a37-4739-a9ec-3ea2171019cf
{"id":"04ffef51-1a37-4739-a9ec-3ea2171019cf","compteNumero":"EX-1798403945","type":"DEBIT","montant":30.000,"statut":"REUSSIE","soldeApres":70.000,"creeA":"2026-12-27T20:39:06.380Z","majA":"2026-12-27T20:39:06.380Z"}
```

Même clé et même montant : `200`, même transaction, solde non redébité. Même clé avec `"montant":40` : `422`.

Solde insuffisant (`"montant":500`) : `409`, et une transaction `REFUSEE` est enregistrée (pour que le rejeu renvoie le même 409)

```
{"detail":"Solde insuffisant","instance":"/api/v1/comptes/EX-1798403945/debits","status":409,"title":"Conflict"}
```

Montant en texte (`"montant":"10"`) : `400` avec la liste `errors`

```
{"detail":"La demande contient des champs invalides","instance":"/api/v1/comptes/EX-1798403945/debits","status":400,"title":"Bad Request","errors":[{"field":"montant","message":"type ou format invalide"}]}
```

Annulation du débit : `200`, le solde repasse de 90 à 120 (`"statut":"ANNULEE"`) ; seconde annulation : `200` sans second crédit. Suppression d'un compte avec transactions : `409` « Le compte a des transactions liées ».

`304` et `412` : voir [etag.txt](../preuves/etag.txt).

## Erreurs

| Situation | Statut |
| --- | --- |
| Clé d'API absente ou fausse | 401 + `WWW-Authenticate: ApiKey` |
| Montant invalide (texte, 0, négatif, 4 décimales) | 400 avec la liste `errors` |
| Clé absente, JSON mal formé | 400 |
| Compte ou transaction inconnu | 404 |
| Solde insuffisant ; compte déjà existant ; annuler un ajustement ; annuler un crédit déjà dépensé ; supprimer un compte avec transactions | 409 |
| `If-Match` périmé (un débit ou un crédit change aussi la version) | 412 |
| Même clé, montant différent | 422 |
| Mauvais `Content-Type` / `Accept` | 415 / 406 |

## Garanties

Le débit est un seul `UPDATE compte SET solde = solde - :m WHERE numero = :n AND solde >= :m` (`CompteRepository.debiter`) : jamais de solde négatif. Le test `dixDebitsSimultanesSurUnSolde` envoie 10 débits de 20 sur un solde de 100 : exactement 5 `REUSSIE`, 5 `REFUSEE`, solde final 0. Les numéros de compte sont masqués dans les logs (3 derniers caractères).
