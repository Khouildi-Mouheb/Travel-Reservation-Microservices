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
| `SuiviController` | `/sante` et `/metriques` |
| `SecurityConfig`, `Jetons` | JWT et rôles |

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
| Verrou optimiste | colonne `version` | deux traitements simultanés du même séjour |

**Paiement sans réponse.** On ne sait pas si le client a été débité. Le séjour passe `A_VERIFIER`, puis la reprise renvoie le même débit avec la même clé : s'il avait réussi, Paiement renvoie la transaction existante ; sinon, il débite. Si les réservations ont expiré entre-temps, la confirmation est refusée et le client est remboursé.

**Annulation refusée.** Une annulation n'est terminée que si le service répond 2xx, ou 409 pour une réservation déjà expirée. Une erreur comme 401 laisse le séjour en `COMPENSATION_INCOMPLETE` : elle n'est jamais comptée comme réussie.

## 5. Garanties

| Propriété | Garantie ? |
| --- | --- |
| Pas de double réservation ni de double débit | Oui, avec Vol, Hôtel B et Paiement |
| Un séjour inachevé finit par se terminer | Oui, dès que les services répondent |
| Tout ou rien instantané | Non : des états intermédiaires sont visibles (202) |
| Réservation dont la réponse est perdue | Libérée par expiration (10 min) avec Vol et Hôtel B ; jamais avec Hôtel A |

## 6. Lien avec le cours SOA

| Notion | Dans le projet |
| --- | --- |
| Couplage faible, contrat | `openapi.yaml`, une base par service, moteurs différents (PostgreSQL et MariaDB) |
| Orchestration | `Saga` |
| Messages dupliqués | idempotence |
| Tolérance aux pannes | délais, tentatives, disjoncteur, reprise |
| Cohérence à terme (BASE) | états `EN_COURS` et `A_VERIFIER`, puis convergence |
| Supervision | journal et métriques en base |

## 7. Limites

Pour garder un code court, l'orchestrateur n'a pas :

- de limite du nombre d'appels simultanés par service (cloisonnement) ;
- d'échéance globale pour un séjour : chaque appel a son propre délai ;
- de prise en compte de l'en-tête `Retry-After` des services ;
- de limitation des tentatives de connexion.
