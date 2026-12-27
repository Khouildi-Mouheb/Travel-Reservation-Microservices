# API du service Paiement

documentation de l'API du Paiement. Contrat : [openapi.yaml](../../paiement-service/src/main/resources/static/openapi.yaml). Swagger UI : `http://localhost:8083/swagger-ui.html`.

| Élément | Valeur |
| --- | --- |
| Port, base | 8083, `paiement_db` (tables `compte`, `transaction_paiement`) |
| Authentification | `X-API-Key` obligatoire |
| En-têtes | `Idempotency-Key` (obligatoire sur débit et crédit), `X-Correlation-ID`, `X-Simulate-*` (si activé) |

## Routes

| Méthode et URI | Rôle | Statuts | Sûre | Idempotente |
| --- | --- | --- | --- | --- |
| `POST /comptes` | Créer `{numero, solde}` | 201 + `Location`, 400, 409 (existe déjà) | non | non |
| `GET /comptes`, `GET /comptes/{numero}` | Lister, lire | 200, 400, 404 | oui | oui |
| `PUT /comptes/{numero}` | Remplacer le solde (crée une transaction `AJUSTEMENT`) | 200, 400, 404 | non | oui (même solde : aucune transaction) |
| `DELETE /comptes/{numero}` | Supprimer (refusé s'il a des transactions) | 204, 404, 409 | non | oui |
| `POST /comptes/{numero}/debits` | Débiter `{montant}` | 201 + `Location`, **200 (rejeu)**, 400, 404, **409 (solde insuffisant)**, 422 | non | **oui, grâce à `Idempotency-Key`** |
| `POST /comptes/{numero}/credits` | Créditer | 201, 200 (rejeu), 400, 404, 422 | non | oui, grâce à la clé |
| `GET /transactions`, `GET /transactions/{id}` | Journal, filtres `compteNumero`, `type`, `statut`, `cle` | 200, 400, 404 | oui | oui |
| `POST /transactions/{id}/annulations` | Opération inverse | 200 (aussi si déjà annulée), 404, 409 | non | oui |

`debits`, `credits` et `annulations` sont des sous-ressources (pas de verbe dans l'URI). Une transaction annulée garde sa ligne avec le statut `ANNULEE`.

## Validation

| Champ | Règle |
| --- | --- |
| `numero` | 1 à 20 caractères parmi `A-Z a-z 0-9 -` |
| `solde` | nombre ≥ 0, 3 décimales au plus, 1 000 000 000 au plus |
| `montant` | nombre (pas du texte) strictement positif, 3 décimales au plus, plafonné par `PAIEMENT_MONTANT_MAX` (1 000 000) |

## Exemples réels (voir [exemples-api.txt](../preuves/exemples-api.txt))

Débit de 30 sur un solde de 100 : `201`, `Location: /transactions/4694494f-...`

```
{"compteNumero":"EX-1798368566","id":"4694494f-42fd-42c5-ac31-3c211fc8bedb","montant":30.000,"soldeApres":70.000,"statut":"REUSSIE","type":"DEBIT"}
```

Même clé et même montant : `200`, même transaction, solde non redébité. Même clé avec `"montant":40` : `422`.

Solde insuffisant (`"montant":500`) : `409`, et une transaction `REFUSEE` est enregistrée (pour que le rejeu renvoie le même 409)

```
{"detail":"Solde insuffisant","instance":"/comptes/EX-1798368566/debits","status":409,"title":"Conflict"}
```

Montant en texte : `400`

```
{"detail":"Le champ 'montant' est obligatoire et doit être un nombre","instance":"/comptes/EX-1798368566/debits","status":400,"title":"Bad Request"}
```

Annulation du débit : `200`, le solde repasse de 90 à 120 (`soldeApres":120.000`, `statut":"ANNULEE"`) ; seconde annulation : `200` sans second crédit. Suppression d'un compte avec transactions : `409` « Le compte a des transactions liées ».

## Erreurs

| Situation | Statut |
| --- | --- |
| Clé d'API absente ou fausse | 401 + `WWW-Authenticate: ApiKey` |
| Montant invalide (texte, 0, négatif, 4 décimales), clé absente, JSON mal formé | 400 |
| Compte ou transaction inconnu | 404 |
| Solde insuffisant ; compte déjà existant ; annuler un ajustement ; annuler un crédit déjà dépensé ; supprimer un compte avec transactions | 409 |
| Même clé, montant différent | 422 |
| Mauvais `Content-Type` / `Accept` | 415 / 406 |

## Garanties

Le débit est un seul `UPDATE compte SET solde = solde - :m WHERE numero = :n AND solde >= :m` (`CompteRepository.debiter`) : jamais de solde négatif. Le test `dixDebitsSimultanesSurUnSolde` envoie 10 débits de 20 sur un solde de 100 : exactement 5 `REUSSIE`, 5 `REFUSEE`, solde final 0. Les numéros de compte sont masqués dans les logs (3 derniers caractères).
