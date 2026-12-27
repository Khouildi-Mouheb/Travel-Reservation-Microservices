# 04. Orchestrateur : fonctionnement et lien avec le cours SOA

## 1. Orchestration plutôt que chorégraphie

L'orchestrateur est le seul à connaître le déroulement d'un séjour. Vol, Hôtel et Paiement ne se parlent jamais. Avantage : tout le processus se lit dans une seule classe, `Saga`. Inconvénient : c'est un point central.

## 2. Le code en un coup d'œil

| Classe | Rôle |
| --- | --- |
| `SejourController` | Routes des séjours, idempotence, réponses HTTP |
| `Saga` | Les 6 étapes et les annulations |
| `Reprise` | Toutes les 30 s, relance les séjours inachevés |
| `ServiceClient`, `Disjoncteur` | Appels HTTP : délais, tentatives, disjoncteur |
| `SuiviController` | `/sante` et `/api/v1/metriques` |
| `SecurityConfig`, `Jetons` | JWT et rôles |
| paquet `dto` | Corps des requêtes et des réponses |

## 3. Déroulement (saga)

| # | Étape | Annulation |
| --- | --- | --- |
| 1 | `VOL_VERIFIER` : le vol part le jour du début du séjour | |
| 2 | `VOL_RESERVER` (provisoire, 10 min) | `VOL_ANNULER` |
| 3 | `HOTEL_RESERVER` (provisoire, 10 min) | `HOTEL_ANNULER` |
| 4 | `PAIEMENT_DEBITER` | `PAIEMENT_ANNULER` |
| 5 | `VOL_CONFIRMER` | |
| 6 | `HOTEL_CONFIRMER` | |

Si une étape est refusée, on annule dans l'ordre inverse : paiement, hôtel, vol. L'avancement est enregistré en base après chaque étape.

## 4. Tolérance aux pannes

| Mécanisme | Réglage | Ce que ça évite |
| --- | --- | --- |
| Délais | connexion 1 s, lecture 3 s | rester bloqué sur un service lent |
| Nouvelles tentatives | 3 essais (attente 200 puis 400 ms), sur erreur réseau ou 5xx, jamais sur un 4xx | une panne passagère |
| Disjoncteur | 5 échecs de suite : 20 s sans appel | marteler un service en panne |
| Idempotence | une clé stable par appel (`<id du séjour>-vol`, `-hotel`, `-paiement`) | réserver ou débiter deux fois |
| Reprise | toutes les 30 s, séjours sans changement depuis 60 s | un séjour bloqué après un arrêt |
| Verrou optimiste | colonne `version`, aussi visible dans l'`ETag` | deux traitements simultanés du même séjour |

**Paiement sans réponse.** On ne sait pas si le client a été débité. Le séjour passe `A_VERIFIER`, puis la reprise renvoie le même débit avec la même clé : s'il avait réussi, Paiement renvoie la transaction existante ; sinon, il débite. Si les réservations ont expiré entre-temps, la confirmation est refusée et le client est remboursé.

**Annulation refusée.** Une annulation n'est terminée que si le service répond 2xx, ou 409 pour une réservation déjà expirée. Une erreur comme 401 laisse le séjour en `COMPENSATION_INCOMPLETE` : elle n'est jamais comptée comme réussie.

## 5. Garanties

| Propriété | Garantie ? |
| --- | --- |
| Pas de double réservation ni de double débit | Oui, avec Vol, Hôtel B et Paiement |
| Un séjour inachevé finit par se terminer | Oui, dès que les services répondent |
| Tout ou rien instantané | Non : des états intermédiaires sont visibles (202) |
| Réservation dont la réponse est perdue | Libérée par expiration (10 min) avec Vol et Hôtel B ; jamais avec Hôtel A |

## 6. Suivre une requête : corrélation et trace

| | `X-Correlation-ID` | `traceparent` (OpenTelemetry) |
| --- | --- | --- |
| Origine | convention du projet | standard W3C Trace Context |
| Contenu | un identifiant libre, choisi par le client ou généré | `traceId` commun, `spanId` différent pour chaque appel, indicateur d'échantillonnage |
| Renvoyé au client | oui | non |
| Sert à | retrouver une demande avec le client ou le support | voir l'arbre des appels et leurs durées |

Le `RestClient` de l'orchestrateur est construit avec le `RestClient.Builder` de Spring : c'est lui qui ajoute `traceparent` à chaque appel. Chaque ligne de journal contient le `traceId` et le `spanId` ; l'Hôtel A les a aussi, mais pas le `X-Correlation-ID`.

Extrait réel, un séjour, première ligne de chaque service :

```
2026-12-27T20:38:58.473Z  INFO [demo-trace-403938][orchestrateur-service] [io-8080-exec-10] [0000663a38bea01290000abcdef12345-77975a60e3847f2e] Séjour ea08de8f-b0cf-4d50-81da-43d6647d09bc : EN_COURS
2026-12-27T20:38:58.504Z  INFO [demo-trace-403938][vol-service] [0000663a38bea01290000abcdef12345-1926888d2687bfdb] Réservation 0faf546c-b76a-4b16-b400-8932cf6c9f10 créée (1 place(s) sur le vol 2)
2026-12-27T20:38:58.543Z  INFO [demo-trace-403938][hotel-service] [0000663a38bea01290000abcdef12345-53c25a5ac2d4f97d] Réservation 2bc342dc-a9f9-4d87-8b3c-f777509b3ff3 créée (chambre 2, du 2027-01-26 au 2027-01-28)
2026-12-27T20:38:58.576Z  INFO [demo-trace-403938][paiement-service] [0000663a38bea01290000abcdef12345-f5788f68a0bd5431] DEBIT de 450.500 réussi sur le compte ***938
```

Rien n'est envoyé sur le réseau par défaut. Avec Jaeger (voir [05](05-demarrage.md)), on voit la même trace avec les durées. Preuve : [trace.txt](preuves/trace.txt).

Limites honnêtes : toutes les requêtes sont tracées (échantillonnage à 100 %, trop pour la production) ; la reprise automatique ouvre une nouvelle trace, sans lien avec la demande d'origine ; les journaux ne sont pas centralisés.

## 7. Lien avec le cours SOA

| Notion | Dans le projet |
| --- | --- |
| Couplage faible, contrat | `openapi.yaml`, une base par service, moteurs différents (PostgreSQL et MariaDB) |
| Orchestration | `Saga` |
| Messages dupliqués | idempotence |
| Tolérance aux pannes | délais, tentatives, disjoncteur, reprise |
| Cohérence à terme (BASE) | états `EN_COURS` et `A_VERIFIER`, puis convergence |
| Supervision | journal et métriques en base, traces OpenTelemetry |

## 8. Limites

Pour garder un code court, l'orchestrateur n'a pas :

- de limite du nombre d'appels simultanés par service (cloisonnement) ;
- d'échéance globale pour un séjour : chaque appel a son propre délai ;
- de prise en compte de l'en-tête `Retry-After` des services ;
- de limitation des tentatives de connexion.
