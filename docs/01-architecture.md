# 01. Architecture et décisions de conception

Ce document explique **pourquoi** l'application est découpée ainsi : les choix de conception, leurs raisons et leurs limites.

## 1. Périmètre choisi

Le texte écrit du sujet décrit un tour operator avec deux fournisseurs simulés (hôtel et vol). Le service de paiement a été demandé **à l'oral** : l'orchestrateur coordonne donc « hôtel + avion + paiement + compensation ».

| Dans le périmètre | Hors périmètre (volontairement) |
| --- | --- |
| Réserver un séjour (vol + hôtel + paiement) | Catalogue de séjours et recherche multicritère |
| Consulter un séjour, son journal d'étapes, lister ses séjours | Modifier un séjour déjà réservé |
| Annuler un séjour confirmé (remboursement + libération) | Prix dynamiques, promotions, devises |
| Fournisseurs simulés : lents, indisponibles, refus | Vrais fournisseurs externes, vraie banque |
| Authentification par jeton et rôles | Inscription des utilisateurs, fournisseur d'identité externe |

## 2. Décisions de conception

| # | Décision | Justification | Inconvénient assumé |
| --- | --- | --- | --- |
| 1 | **4 services** : Vol, Hôtel, Paiement, Orchestrateur | Chaque service a son contrat, ses données et ses pannes. Les fournisseurs simulés sont naturellement séparés. | Plus de processus à démarrer et à surveiller |
| 2 | **Orchestration** plutôt que chorégraphie | Le déroulé (vol, hôtel, paiement, confirmations) et la compensation sont écrits **à un seul endroit** : faciles à suivre, tracer et tester | L'orchestrateur est un point de coordination (point unique de défaillance sans réplication) |
| 3 | **Une base par service** | Gestion décentralisée des données : un service n'accède jamais à la base d'un autre | Pas de transaction distribuée : d'où la compensation et la cohérence à terme |
| 4 | URI = **noms de ressources** (`/api/v1/vols`, `/api/v1/chambres`, `/api/v1/reservations`, `/api/v1/comptes`, `/api/v1/transactions`, `/api/v1/sejours`). Les actions sont des sous-ressources : `.../confirmations`, `.../annulations`, `.../debits` | Pas de verbe dans l'URI ; une annulation garde une trace consultable (la réservation passe à `ANNULEE`) | Les routes sont un peu plus longues |
| 5 | **Réservation en deux temps avec expiration** : `EN_ATTENTE` (valable 600 s) puis `CONFIRMEE` | Le stock est retenu pendant que le paiement se fait ; si rien n'est confirmé, la réservation **expire seule** (auto-guérison) | Un état intermédiaire est visible par les autres clients |
| 6 | **Idempotence de bout en bout** : l'orchestrateur reçoit une `Idempotency-Key` (propre à chaque client) et envoie une clé par appel, dérivée de l'identifiant du séjour (`<id>-vol`, `-hotel`, `-paiement`) | On peut réessayer sans risque de double réservation ni de double débit | Le serveur doit stocker la clé et une empreinte de la demande |
| 7 | **Atomicité sans verrou long** : un seul `UPDATE` conditionnel (`WHERE nombre_dispo >= :n`, `WHERE solde >= :m`) | Pas de survente ni de solde négatif, même en cas de demandes simultanées | Le code est moins « objet » (requêtes écrites à la main) |
| 8 | **Hôtel : une « chambre » est un type de chambre** (colonne `nombre_total`). Version B : disponibilité **nuit par nuit** avec verrou de ligne. Version A : simple compteur. Même contrat pour A et B | Permet de comparer deux niveaux de robustesse avec le même orchestrateur | Un vrai hôtel gérerait des chambres numérotées (non fait) |
| 9 | **Paiement avec journal** `transaction_paiement` (DEBIT, CREDIT, AJUSTEMENT ; REUSSIE, REFUSEE, ANNULEE). Un débit refusé est **enregistré** | Le rejeu d'un débit refusé renvoie la même réponse 409 ; l'annulation est l'opération inverse | Le solde de création d'un compte n'est pas journalisé |
| 10 | **Sécurité en deux niveaux** : clé d'API entre services ; **JWT et rôles** sur l'orchestrateur | Adapté au périmètre : seuls l'orchestrateur et un client de démonstration appellent les services | JWT HS256 émis par l'orchestrateur lui-même ; HTTPS seulement avec le profil `tls` (voir [sécurité](03-bonnes-pratiques-et-codes-http.md#6-sécurité)) |
| 11 | **Erreurs** : métier = 4xx (jamais 500), technique = 5xx / 503 avec `Retry-After`, tout en `application/problem+json` | Le client distingue « je me suis trompé » de « réessayer plus tard » | |
| 12 | **Résilience écrite à la main** (timeouts, retry, disjoncteur) | Nous comprenons et pouvons expliquer chaque mécanisme | Moins complet qu'une bibliothèque éprouvée |
| 13 | **Aucun repli qui masque un doute** : paiement inconnu = `A_VERIFIER` (202) | Jamais de faux succès | Le client doit gérer un état « à vérifier » |
| 14 | **DTO et Bean Validation** dans les cinq projets, conversions écrites à la main | Le contrat est séparé des tables ; toutes les erreurs de forme sont signalées ensemble | Plus de petites classes |
| 15 | **Prix** : vol = prix par place ; hôtel = prix par nuit et par chambre ; `montantTotal` figé à la création | Le total ne change pas si le prix change après | |
| 16 | **PostgreSQL pour l'orchestrateur**, MariaDB pour les autres | Une base par service : chacun choisit la sienne sans gêner les autres | Deux moteurs à faire tourner (réglé par Docker Compose) |
| 17 | **Métriques en base** : durée, tentatives et résultat de chaque appel dans `etape_sejour` | Le journal sert aussi de mesure ; un `SELECT` suffit, sans outil en plus | Pas de graphiques ni d'alertes |
| 18 | **Routes sous `/api/v1`** | Un changement incompatible pourra vivre dans `/api/v2` sans casser les clients | URI un peu plus longues |
| 19 | **`ETag` et `If-Match` facultatif** (sauf Hôtel A) | Évite d'écraser la modification d'un autre client | Une colonne `version` à tenir à jour |
| 20 | **Traces OpenTelemetry**, sans envoi réseau par défaut | Un même `traceId` dans les quatre services, avec un format standard | Jaeger est à lancer à part pour voir les durées |

## 3. Composants et appels

L'appel va toujours dans le même sens : seul l'orchestrateur appelle les trois autres services.

```mermaid
flowchart LR
    C["Client JWT"] --> O["Orchestrateur"]
    O -->|disjoncteur, retry, timeout| V["Vol"]
    O -->|disjoncteur, retry, timeout| H["Hôtel"]
    O -->|disjoncteur, retry, timeout| P["Paiement"]
    O -.->|tâche de reprise| O
```

## 4. Séquence d'un séjour réussi

```mermaid
%%{init: {"sequence": {"mirrorActors": false}}}%%
sequenceDiagram
    autonumber
    participant C as Client
    participant O as Orchestrateur
    participant V as Vol
    participant H as Hôtel
    participant P as Paiement
    C->>O: POST /api/v1/sejours (Bearer, Idempotency-Key)
    O->>V: GET /api/v1/vols/{id}
    O->>V: POST /api/v1/reservations (EN_ATTENTE)
    O->>H: POST /api/v1/reservations (EN_ATTENTE)
    O->>P: POST /api/v1/comptes/{n}/debits
    O->>V: POST /api/v1/reservations/{id}/confirmations
    O->>H: POST /api/v1/reservations/{id}/confirmations
    O-->>C: 201 CONFIRME
```

Journal réel d'un séjour confirmé ([docs/preuves/orchestrateur.txt](preuves/orchestrateur.txt)) :

| Étape | Résultat | Statut HTTP |
| --- | --- | --- |
| VOL_VERIFIER | OK | 200 |
| VOL_RESERVER | OK | 201 |
| HOTEL_RESERVER | OK | 201 |
| PAIEMENT_DEBITER | OK | 201 |
| VOL_CONFIRMER | OK | 200 |
| HOTEL_CONFIRMER | OK | 200 |

## 5. Séquence d'un échec de paiement avec compensation

```mermaid
%%{init: {"sequence": {"mirrorActors": false}}}%%
sequenceDiagram
    autonumber
    participant C as Client
    participant O as Orchestrateur
    participant V as Vol
    participant H as Hôtel
    participant P as Paiement
    C->>O: POST /api/v1/sejours
    O->>V: réserver
    V-->>O: 201
    O->>H: réserver
    H-->>O: 201
    O->>P: débiter
    P-->>O: 409 solde insuffisant
    O->>H: annuler la réservation
    O->>V: annuler la réservation
    O-->>C: 409 SOLDE_INSUFFISANT (séjour ECHEC)
```

Journal réel (scénario (d)) : `VOL_VERIFIER OK 200`, `VOL_RESERVER OK 201`, `HOTEL_RESERVER OK 201`, `PAIEMENT_DEBITER REFUS 409`, `HOTEL_ANNULER OK 200`, `VOL_ANNULER OK 200`. Il n'y a pas de `PAIEMENT_ANNULER` : le paiement n'avait pas eu lieu.

## 6. États d'un séjour

```mermaid
stateDiagram-v2
    [*] --> EN_COURS
    EN_COURS --> CONFIRME: 6 étapes réussies
    EN_COURS --> A_VERIFIER: résultat du paiement inconnu
    EN_COURS --> COMPENSATION_INCOMPLETE: annulations en cours ou inachevées
    A_VERIFIER --> EN_COURS: reprise, même débit renvoyé avec la même clé
    COMPENSATION_INCOMPLETE --> ECHEC: annulations terminées
    CONFIRME --> COMPENSATION_INCOMPLETE: annulation demandée par le client
    COMPENSATION_INCOMPLETE --> ANNULE: annulation client terminée
```

## 7. États d'une réservation (Vol et Hôtel B)

```mermaid
stateDiagram-v2
    [*] --> EN_ATTENTE: POST /api/v1/reservations
    EN_ATTENTE --> CONFIRMEE: confirmation avant expireA
    EN_ATTENTE --> ANNULEE: annulation
    CONFIRMEE --> ANNULEE: annulation
    EN_ATTENTE --> EXPIREE: expireA dépassée, tâche planifiée
```

L'Hôtel A n'a pas l'état `EXPIREE` (aucune expiration).

## 8. États du disjoncteur (un par service distant)

```mermaid
stateDiagram-v2
    [*] --> CLOSED
    CLOSED --> OPEN: 5 échecs consécutifs
    OPEN --> CLOSED: 20 s écoulées, un seul nouvel échec rouvre aussitôt
```

## 9. Disponibilité nuit par nuit (Hôtel B)

Exemple réel (`GET /api/v1/chambres/{id}/disponibilites`, chambre de 2 unités, une réservation du 26 au 28) :

| Nuit | Réservées | Disponibles |
| --- | --- | --- |
| 2027-01-26 | 1 | 1 |
| 2027-01-27 | 1 | 1 |
| 2027-01-28 | 0 | 2 |
| 2027-01-29 | 0 | 2 |

Une réservation occupe les nuits de `dateDebut` (incluse) à `dateFin` (exclue) : un client qui part le 28 ne gêne pas celui qui arrive le 28.

## 10. Modèle de données

```mermaid
erDiagram
    VOL ||--o{ RESERVATION_VOL : vol_id
    CHAMBRE ||--o{ RESERVATION_HOTEL : chambre_id
    COMPTE ||--o{ TRANSACTION_PAIEMENT : compte_numero
    SEJOUR ||--o{ ETAPE_SEJOUR : sejour_id
```

| Base | Table | Colonnes importantes |
| --- | --- | --- |
| `vol_db` | `vol` | `numero_vol`, `depart`, `arrivee`, `date_depart`, `nombre_total`, `nombre_dispo`, `prix` |
| `vol_db` | `reservation_vol` | `vol_id`, `nombre`, `montant_total`, `statut`, `cle_idempotence` (UNIQUE), `empreinte`, `version`, `expire_a` |
| `hotel_db` (B) | `chambre` | `type`, `capacite`, `nombre_total`, `prix` (pas de `nombre_dispo`) |
| `hotel_db` (B) | `reservation_hotel` | `chambre_id`, `nombre`, `date_debut`, `date_fin`, `montant_total`, `statut`, `cle_idempotence` (UNIQUE), `empreinte`, `version`, `expire_a` |
| `hotel_simple_db` (A) | `chambre` | idem avec `nombre_dispo` (compteur) |
| `hotel_simple_db` (A) | `reservation_hotel` | idem, `cle_idempotence` non unique, pas de `empreinte`, `version` ni `expire_a` |
| `paiement_db` | `compte` | `numero`, `solde` (CHECK `solde >= 0`), `version` |
| `paiement_db` | `transaction_paiement` | `type`, `montant`, `statut`, `solde_apres`, `cle_idempotence` (UNIQUE), `empreinte` |
| `orchestrateur_db` | `sejour` | `client_id` + `cle_idempotence` (UNIQUE), `version` (verrou optimiste), `statut`, `cause`, `detail`, `resa_vol_id`, `resa_hotel_id`, `transaction_id`, `montant_vol`, `montant_hotel`, `duree_ms` |
| `orchestrateur_db` | `etape_sejour` | `sejour_id`, `etape`, `resultat`, `http_status`, `detail`, `tentatives`, `duree_ms` |

`orchestrateur_db` est sur PostgreSQL, les autres sur MariaDB. Preuve pour les tables MariaDB (10.4.34) : [docs/preuves/mariadb-tables.txt](preuves/mariadb-tables.txt).
