# 04. Orchestrateur : patrons, garanties et lien avec le cours SOA

Patrons de l'orchestrateur et lien avec le module SOA : orchestration, tolérance aux pannes, garanties et convergence.

> Remarque de vocabulaire : « saga » et « compensation » ne figurent pas dans le cours ; ce sont les noms usuels du patron utilisé ici.

## 1. Orchestration plutôt que chorégraphie

L'orchestrateur est le **seul** à connaître le déroulement d'un séjour. Les services Vol, Hôtel et Paiement ne se parlent jamais entre eux : chacun répond à des appels et ignore le reste du scénario. Avantages : un seul endroit où lire et modifier le processus, un état global observable (`GET /sejours/{id}`) ; inconvénient : l'orchestrateur est un point central (limité par la reprise et par le fait qu'il ne détient aucune donnée métier des autres services).

## 2. Déroulement (saga en 6 étapes)

| # | Étape | Appel | Compensation |
| --- | --- | --- | --- |
| 1 | `VOL_VERIFIER` | `GET /vols/{id}` | aucune (lecture) |
| 2 | `VOL_RESERVER` | `POST /reservations` (Vol, clé `<clé>-vol`) | `VOL_ANNULER` |
| 3 | `HOTEL_RESERVER` | `POST /reservations` (Hôtel, clé `<clé>-hotel`) | `HOTEL_ANNULER` |
| 4 | `PAIEMENT_DEBITER` | `POST /comptes/{n}/debits` (clé `<clé>-paiement`) | `PAIEMENT_ANNULER` |
| 5 | `VOL_CONFIRMER` | `POST .../confirmations` | |
| 6 | `HOTEL_CONFIRMER` | `POST .../confirmations` | |

Les réservations sont d'abord **provisoires** (`EN_ATTENTE`, durée 600 s) ; elles ne deviennent définitives qu'une fois le paiement obtenu. Une compensation s'exécute dans l'ordre inverse (paiement, hôtel, vol). Le journal des étapes est conservé en base (`etape_sejour`) et visible dans `GET /sejours/{id}`.

Statuts du séjour : `EN_COURS`, `CONFIRME`, `ECHEC` (refus métier, compensé), `A_VERIFIER` (résultat inconnu, par exemple paiement sans réponse), `COMPENSATION_INCOMPLETE` (une annulation n'a pas abouti), `ANNULE` (annulation demandée par le client).

## 3. Tolérance aux pannes

| Mécanisme | Réglage | Où | Ce que ça évite |
| --- | --- | --- | --- |
| Délai de connexion | 1 s | `ClientHttp` | attendre un service injoignable |
| Délai de lecture | 3 s | `ClientHttp` | rester bloqué sur un service lent |
| Nouvelle tentative (retry) | 3 essais, attente 200 ms doublée avec aléa (jitter), plafond 2 s, `Retry-After` respecté jusqu'à 2 s ; seulement sur erreur réseau ou 502/503/504, **jamais** sur un 4xx | `ClientHttp` (intégré, pas de classe séparée) | une panne passagère |
| Disjoncteur | ouvert après 5 échecs consécutifs, 20 s d'ouverture, puis `HALF_OPEN` | `Disjoncteur` | marteler un service en panne |
| Cloisonnement (bulkhead) | 10 appels simultanés par service (sémaphore) | `Cloisonnement` | un service lent qui épuise tous les fils |
| Échéance globale | 120 s par séjour | `SejourService` | un séjour qui dure indéfiniment |
| Idempotence | clés dérivées stables, empreinte SHA-256 | services + `SejourService` | double réservation lors d'un retry |
| Reprise planifiée | toutes les 30 s | `ReprisePlanifiee`, `RepriseService` | un séjour resté bloqué après un crash |

Le retry n'est sûr que parce que **chaque appel est idempotent** : voir la comparaison Hôtel A / Hôtel B dans [03](03-bonnes-pratiques-et-codes-http.md) (§ 4).

## 4. Garanties et non-garanties

| Propriété | Garantie ? | Explication |
| --- | --- | --- |
| Pas de double réservation lors d'un retry | **Oui** | clés d'idempotence + empreinte |
| Pas de surréservation (stock négatif) | **Oui** | `UPDATE` conditionnel / verrou de chambre |
| Pas de double débit | **Oui** | transaction identifiée par la clé |
| Un séjour ne reste pas bloqué indéfiniment | **Oui, à terme** | reprise toutes les 30 s sur les séjours périmés (`stale-seconds` = 150) avec verrou `verrou_jusqua` |
| Une réservation provisoire non confirmée libère le stock | **Oui** | expiration après 600 s |
| Atomicité globale (tout ou rien instantané) | **Non** | pas de transaction distribuée ; états intermédiaires visibles |
| Isolation entre séjours concurrents | **Non** | un client peut voir un stock provisoirement réservé |
| Réponse immédiate toujours définitive | **Non** | 202 possible (`EN_COURS`, `A_VERIFIER`) ; le client interroge ensuite |
| Compensation toujours réussie | **Non** | sinon `COMPENSATION_INCOMPLETE`, reprise ultérieure |

Risque résiduel connu : une requête de paiement très tardive peut arriver après que la reprise a conclu « introuvable ». Une panne pendant les confirmations laisse le séjour `EN_COURS` pour la reprise.

## 5. Convergence

Le système converge vers un état cohérent grâce à trois leviers combinés :

1. **Reprise** (`ReprisePlanifiee`, toutes les 30 s) : reprend les séjours `EN_COURS`, `A_VERIFIER`, `COMPENSATION_INCOMPLETE` périmés et refait les étapes manquantes ou compense ; un verrou à durée limitée évite que deux instances traitent le même séjour.
2. **Expiration** (TTL 600 s) : une réservation `EN_ATTENTE` jamais confirmée est libérée par le service concerné.
3. **Idempotence** : refaire une étape est toujours sans danger.

## 6. Scénarios de panne

| Scénario | Résultat | Preuve |
| --- | --- | --- |
| Vol complet / chambre complète | 409, rien à compenser ou compensation partielle | [scenarios.txt](preuves/scenarios.txt) (c) |
| Solde insuffisant | 409 `SOLDE_INSUFFISANT`, hôtel puis vol annulés, statut `ECHEC` | (d) |
| Annulation par le client | `ANNULE`, stocks et solde restitués | (e) |
| Hôtel arrêté | 503 `SERVICE_INDISPONIBLE`, vol restitué, puis « Disjoncteur ouvert » | section panne, [disjoncteur.txt](preuves/disjoncteur.txt) |
| Paiement lent (3,5 s) | dépasse le délai de lecture de 3 s (testé directement sur Paiement) | (f) |
| Rejeu de la même demande | 200, aucun doublon | (b) |
| Même clé, demande différente | 422 | (b) |

## 7. Lien avec le cours SOA

| Notion SOA | Où dans le projet |
| --- | --- |
| Couplage faible, contrat | contrats `openapi.yaml` ; services indépendants, une base chacun |
| Orchestration de services | `SejourService` |
| Fiabilité des échanges, messages dupliqués | idempotence, retry, empreinte |
| Tolérance aux pannes | retry, disjoncteur, cloisonnement, délais, reprise |
| Cohérence à terme (BASE) plutôt que ACID global | séjour `EN_COURS` puis convergence |
| CAP | on privilégie la **disponibilité** : on répond 202 ou 503 au lieu de bloquer, et on réconcilie plus tard |
| Les fausses hypothèses du calcul distribué | le réseau n'est pas fiable, la latence n'est pas nulle : timeouts et retry ; les services peuvent tomber : disjoncteur |
| Sécurité des services | JWT (voir [03](03-bonnes-pratiques-et-codes-http.md#6-sécurité)) |

## 8. Limites

- Pas de file de messages : l'orchestrateur appelle en synchrone ; un message perdu est rattrapé par la reprise.
- Un seul orchestrateur testé ; le verrou de reprise est prévu pour plusieurs instances mais non éprouvé.
- Délai de lecture de 3 s : un paiement lent mais réussi est traité comme inconnu, puis résolu par la reprise.
- Les en-têtes `X-Simulate-*` ne sont pas relayés par l'orchestrateur : la simulation de pannes se teste en direct sur les services.
