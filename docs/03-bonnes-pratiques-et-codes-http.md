# 03. Bonnes pratiques, patterns et codes HTTP (services Vol, Hôtel et Paiement)

Bonnes pratiques REST, patterns et codes HTTP des services Vol, Hôtel et Paiement. Les références « ch. N » renvoient aux chapitres du cours Services Web.

## 1. Cours (Quarkus) et projet (Spring Boot)

Le cours illustre avec Quarkus ; le projet est en Spring Boot (notre choix).

| Cours (Quarkus) | Projet (Spring Boot) |
| --- | --- |
| Resource (`@Path`, `@GET`) | `@RestController` (paquet `controller`) |
| Service, Repository | `service`, `repository` (Spring Data JPA) |
| Bean Validation sur un DTO | **Validation manuelle** dans le service, corps lus en `Map<String, Object>` : limite assumée, le cours recommande des DTO validés |
| `ExceptionMapper` et problem+json | `ResponseStatusException` et `GestionErreurs` (RFC 9457, `instance` ajouté) |
| SmallRye OpenAPI et Swagger UI | `openapi.yaml` écrit à la main (contract-first), affiché par **springdoc** (Swagger UI) |
| REST Client typé | `RestClient` encapsulé dans `ClientHttp` (orchestrateur) |
| OIDC / Keycloak, Access Token JWT | JWT HS256 émis et vérifié par l'orchestrateur (nimbus-jose-jwt) : limite par rapport à un vrai fournisseur OIDC |
| SmallRye Fault Tolerance (`@Retry`, `@CircuitBreaker`, `@Bulkhead`) | classes écrites à la main : `ClientHttp` (retry), `Disjoncteur`, `Cloisonnement` |
| `@QuarkusTest`, REST Assured, WireMock | `@SpringBootTest`, `MockMvc`, `MockRestServiceServer`, H2 |

## 2. Bonnes pratiques appliquées

Les trois services partagent le même modèle. La colonne « Vol / Hôtel B / Paiement » dit où c'est fait ; Hôtel A n'applique qu'une partie (voir § 4).

| Bonne pratique | Comment on l'applique | Où (classe, fichier) | Cours |
| --- | --- | --- | --- |
| URI = noms de ressources, sans verbe | `/vols`, `/chambres`, `/reservations`, `/comptes`, `/transactions` ; actions en sous-ressources `/confirmations`, `/annulations`, `/debits`, `/credits` | `VolController`, `ChambreController`, `ReservationController`, `CompteController`, `TransactionController` | ch. 2 |
| Méthodes et sémantique (sûre / idempotente) | `GET` sûr ; `PUT` et `DELETE` idempotents ; `POST` rendu idempotent par `Idempotency-Key` | tableaux de [02-api/](02-api/) | ch. 2 |
| Statuts précis | 201 + `Location` à la création, 200 au rejeu, 409 conflit d'état, 422 clé réutilisée, 404, 400 | contrôleurs et services | ch. 2 |
| `Location` sur chaque 201 | `ResponseEntity.created(URI...)` | contrôleurs | ch. 2 |
| Validation des entrées | type, bornes et format vérifiés avant tout traitement ; un champ de mauvais type donne 400, jamais 500 | `Saisie` (dans chaque service) | ch. 3 |
| Erreurs normalisées | `application/problem+json` avec `status`, `title`, `detail`, `instance` | `GestionErreurs`, `ProblemeJson` | ch. 3 |
| Types de contenu | `consumes` / `produces` explicites ; 415 pour un mauvais `Content-Type`, 406 pour un `Accept` impossible | annotations de mapping, test `securiteEtTypesDeContenu` | ch. 1 |
| Pagination et filtres | `page` (défaut 0), `size` (défaut 20, maximum 100), filtres facultatifs, `X-Total-Count` | `lister(...)` des services | ch. 2 |
| **Idempotence** | clé obligatoire, stockée avec une **empreinte SHA-256** de la demande ; même clé et même demande : rejeu (200) ; même clé et autre demande : 422 ; deux demandes simultanées : l'unicité en base départage | `Empreinte`, `ReservationService.reserver`, `TransactionService` | ch. 4 |
| **Atomicité** | un seul `UPDATE` conditionnel, pas de lecture puis écriture | `VolRepository.retirerPlaces`, `CompteRepository.debiter` | ch. 3 |
| Gestion du temps | `Clock` injecté, dates en UTC, expiration automatique des réservations | `ClockConfig`, `ExpirationTask` | ch. 4 |
| Simulation de lenteur et de pannes | `X-Simulate-Delay-Ms`, `X-Simulate-Status` (500, 503, 504), désactivée par défaut | `SimulationFilter` | ch. 6 |
| Traçabilité | `X-Correlation-ID` repris ou généré, mis dans le MDC et renvoyé ; aucun secret dans les logs ; numéros de compte masqués | `CorrelationFilter`, `Masque` | ch. 6 |
| Sécurité | clé d'API en temps constant, 401 + `WWW-Authenticate: ApiKey` | `ApiKeyFilter` | ch. 5 |
| Contrat | `openapi.yaml` 3.1.1 écrit à la main, **validé par un outil**, et Swagger UI | `static/openapi.yaml`, `DocumentationTest` | ch. 3 |
| Tests | nominal et erreurs, concurrence, horloge simulée | [06-tests-et-preuves.md](06-tests-et-preuves.md) | ch. 6 |

## 3. Codes HTTP utilisés

| Code | Quand, dans ces services | Exemple réel |
| --- | --- | --- |
| **200** | Lecture, modification, **rejeu** d'une demande déjà traitée, confirmation ou annulation (même répétée) | `POST /reservations` avec la même clé : 200, même `id` |
| **201** | Création ; toujours avec `Location` | `POST /vols`, `POST /reservations`, `POST .../debits` |
| **202** | Orchestrateur : traitement non terminé (`EN_COURS`, `A_VERIFIER`, `COMPENSATION_INCOMPLETE`) | paiement dont la réponse est perdue |
| **204** | Suppression réussie | `DELETE /vols/{id}` |
| **400** | Corps, paramètre ou en-tête invalide ou manquant ; type faux ; dates invalides | `"montant":"10"` (texte) ; `Idempotency-Key` absente |
| **401** | Pas de clé d'API (services) ou pas de jeton valide (orchestrateur) ; avec `WWW-Authenticate` | requête sans `X-API-Key` |
| **403** | Authentifié mais interdit : séjour d'un autre client ; administrateur qui crée un séjour | `GET /sejours/{id}` avec le jeton d'un autre client |
| **404** | Ressource inexistante | `GET /vols/999999` |
| **406** | `Accept` impossible à satisfaire | `Accept: application/xml` |
| **409** | Conflit avec l'**état** : plus de stock, nuit complète, solde insuffisant, transition interdite, suppression bloquée | `Plus assez de places disponibles` |
| **415** | `Content-Type` non supporté | corps `text/plain` |
| **422** | Demande bien formée mais **contenu incohérent** : même clé d'idempotence, demande différente | même clé, `"nombre":2` au lieu de 1 |
| **429** | Trop de tentatives de connexion (orchestrateur) ; avec `Retry-After` | 6e mauvais secret |
| **503** | Service indisponible ; avec `Retry-After` | hôtel arrêté ; panne simulée |

Les distinctions à retenir :

- **401 ou 403 ?** 401 : on ne sait pas qui vous êtes (pas de clé, jeton absent ou invalide). 403 : on sait qui vous êtes, mais vous n'avez pas le droit (séjour d'un autre client, rôle insuffisant).
- **400 ou 422 ?** 400 : la requête est mal formée ou une valeur est invalide (forme). 422 : elle est bien formée mais incohérente avec une règle d'idempotence (même clé, autre contenu).
- **409 ou 422 ?** 409 : la demande est valide mais **l'état actuel** l'empêche (plus de places). 422 : c'est la demande elle-même qui contredit la précédente.
- **201 ou 200 sur un `POST` ?** 201 : une ressource a été créée. 200 : rejeu, rien n'a été recréé.
- **Pourquoi `POST .../annulations` plutôt que `DELETE` ?** La réservation reste consultable avec son statut (`ANNULEE`) : on garde l'historique ; le cours conseille de modéliser une annulation comme une ressource.
- **Pourquoi un 503 porte `Retry-After` ?** Pour dire au client combien de temps attendre avant de réessayer (2 s pour une panne simulée, 5 s sur un séjour indisponible).

## 4. Hôtel A contre Hôtel B

Le même orchestrateur fonctionne avec A ou B, ce qui permet de **comparer deux niveaux de robustesse**.

| Critère | Hôtel A (simple) | Hôtel B (robuste) |
| --- | --- | --- |
| Disponibilité | compteur `nombre_dispo`, indifférent aux dates | nuit par nuit, verrou de ligne |
| Idempotence | aucune (clé facultative, seulement enregistrée) | clé obligatoire, unique, empreinte |
| Expiration | aucune | 600 s, statut `EXPIREE` |
| Concurrence | `UPDATE` conditionnel sur le compteur | verrou pessimiste + calcul d'occupation |
| Simulation de pannes | non | oui |
| Corrélation | non | oui |
| Erreurs | format Spring standard | `application/problem+json` |
| OpenAPI et Swagger UI | oui | oui |
| Tests | 11 | 28 |

**Ce que la comparaison démontre**, avec la preuve exécutée ([scenarios.txt](preuves/scenarios.txt), scénario (k)) :

| Même clé `Idempotency-Key` envoyée deux fois | Hôtel A | Hôtel B |
| --- | --- | --- |
| 1re requête | 201, nouvelle réservation | 201, nouvelle réservation |
| 2e requête | **201, une seconde réservation**, stock décrémenté deux fois (5 → 3) | **200, la même réservation**, stock inchangé |

Conséquence : une nouvelle tentative de l'orchestrateur après un timeout est **sans danger avec B** et **dangereuse avec A**. L'orchestrateur est conçu pour B.

## 5. Écarts assumés par rapport au cours

| Écart | Explication |
| --- | --- |
| Pas de DTO ni de Bean Validation | simplicité ; la validation est faite à la main et testée |
| Pas d'`ETag` / `If-Match` (412) | la concurrence est gérée par `UPDATE` conditionnels et verrous, pas par versions de ressource |
| Pas de versionnement d'URI | un seul contrat, version `1.0.0` dans l'OpenAPI |
| Pagination par page et taille, pas par curseur | suffisant pour les volumes du projet |
| Authentification par JWT local, pas OIDC | voir § 6 |

## 6. Sécurité

Mécanismes de sécurité du projet (chapitre 5 du cours). Les valeurs données sont des valeurs de **démonstration** ; aucun secret réel n'est dans le dépôt. Preuves : [securite.txt](preuves/securite.txt) et [scenarios.txt](preuves/scenarios.txt) (scénarios (h), (j), (j bis)) ; 11 tests dans `SecuriteTest`.

### 6.1 Authentification et autorisation

- **Authentification** : prouver qui on est. Entre services : une clé d'API partagée. Pour un client de l'orchestrateur : un secret échangé contre un jeton JWT.
- **Autorisation** : décider ce que cette identité a le droit de faire. Ici : un rôle (`CLIENT` ou `ADMIN`) et un contrôle de propriétaire sur chaque séjour.

### 6.2 Schéma

```mermaid
%%{init: {"sequence": {"mirrorActors": false}}}%%
sequenceDiagram
    autonumber
    participant C as Client
    participant O as Orchestrateur
    participant S as Services Vol, Hôtel, Paiement
    C->>O: POST /auth/token
    O-->>C: 200 access_token (JWT, 15 min)
    C->>O: POST /sejours (Bearer)
    O->>O: vérifier signature, iss, aud, exp, rôle
    O->>S: appels avec X-API-Key
    S-->>O: réponses
    O-->>C: 201, 409 ou 503
```

### 6.3 Mécanismes

| Mécanisme | Où | Détail |
| --- | --- | --- |
| Clé d'API `X-API-Key` | Vol, Hôtel, Paiement | comparée en temps constant ; 401 + `WWW-Authenticate: ApiKey` ; les pages de documentation en sont exemptées |
| JWT HS256 | orchestrateur, `/sejours` | `JwtFilter`, `JetonService` (nimbus-jose-jwt) ; 401 + `WWW-Authenticate: Bearer error="invalid_token"` |
| Rôles `CLIENT` / `ADMIN` | `SejourService` | voir matrice § 6.5 |
| Contrôle de propriétaire | `SejourService.verifierProprietaire` | 403 si le séjour appartient à un autre client |
| Mots de passe en BCrypt | `AuthentificationService` | les propriétés ne contiennent que des empreintes |
| Identifiants inconnus ou faux | `/auth/token` | **même** message et même 401 (« Identifiants invalides ») ; une empreinte factice est calculée pour un client inconnu afin d'égaliser le temps |
| Limitation des tentatives | `LimiteurTentatives` | 5 échecs en 60 s par identifiant et par adresse IP, puis 429 + `Retry-After` |
| Jeton non mis en cache | `/auth/token` | `Cache-Control: no-store`, `Pragma: no-cache` |
| Validation des entrées | `Saisie` | sujet du jeton limité à `[A-Za-z0-9._-]{1,50}`, clé d'idempotence à 90 caractères |
| Erreurs sans fuite | `GestionErreurs` | pas de trace ni de détail interne |
| Pas de secret dans les journaux | tous | jetons jamais écrits (test `leJetonNApparaitJamaisDansLesLogs`) ; numéros de compte masqués côté Paiement |
| Clé de service sortante | orchestrateur | `security.service-api-key` |

### 6.4 Contenu d'un jeton

Exemple de **démonstration** (valeurs inventées, signature absente) :

```json
{
  "iss": "tour-operator-orchestrateur",
  "sub": "client-demo",
  "aud": "tour-operator-api",
  "iat": 1798368000,
  "exp": 1798368900,
  "jti": "0b6f1c1e-1111-2222-3333-444455556666",
  "roles": ["CLIENT"]
}
```

| Claim | Sens |
| --- | --- |
| `iss` | émetteur : doit être exactement `tour-operator-orchestrateur` |
| `sub` | identifiant du client ; sert au contrôle de propriétaire |
| `aud` | destinataire : doit être exactement `tour-operator-api` |
| `iat` | date d'émission |
| `exp` | expiration (15 min = 900 s) |
| `jti` | identifiant unique du jeton |
| `roles` | rôles connus uniquement (`CLIENT`, `ADMIN`) |

Contrôles faits à chaque requête sur `/sejours` : algorithme exactement HS256 (un jeton sans signature ou avec un autre algorithme est refusé), signature, `iss`, `aud`, `exp` (30 s de tolérance d'horloge), forme de `sub`, rôles connus. Un échec renvoie 401.

### 6.5 Matrice d'autorisation

| Route | Sans jeton | CLIENT | ADMIN |
| --- | --- | --- | --- |
| `POST /auth/token` | public (limité à 5 échecs / 60 s) | | |
| `GET /sante` | public | | |
| `POST /sejours` | 401 | 201 / 200 / 202 / 409 / 503 | **403** (un administrateur ne crée pas de séjour) |
| `GET /sejours` | 401 | ses séjours seulement | tous ; filtre `clientId` possible |
| `GET /sejours/{id}` et `/journal` | 401 | 200 si c'est le sien, sinon **403** | 200 |
| `POST /sejours/{id}/annulations` | 401 | le sien, sinon **403** | autorisé |

Exemples réels ([securite.txt](preuves/securite.txt)) : sans jeton, 401 avec `WWW-Authenticate: Bearer` ; jeton de `client-autre` sur le séjour de `client-demo`, 403.

### 6.6 Menaces et parades (vocabulaire OWASP API)

| Menace | Parade dans le projet |
| --- | --- |
| Accès à l'objet d'un autre (BOLA) | contrôle de propriétaire : 403 |
| Jeton falsifié, `alg=none` | algorithme et signature vérifiés ; test dans `SecuriteTest` |
| Jeton volé | durée courte (15 min) ; **pas de HTTPS ni de révocation** (limite) |
| Force brute sur `/auth/token` | limiteur (429), message identique, BCrypt |
| Énumération des comptes | même réponse pour client inconnu et mauvais secret |
| Injection, entrées invalides | validation avant traitement, requêtes paramétrées (JPA) |
| Fuite d'information | erreurs neutres, aucun secret dans les journaux |
| Fonction réservée (accès par rôle) | `ADMIN` ne peut pas créer ; `CLIENT` ne voit pas les autres |

### 6.7 Comptes de démonstration et obtention d'un jeton

| Identifiant | Secret (démonstration) | Rôle |
| --- | --- | --- |
| `client-demo` | `Demo-Client-1` | CLIENT |
| `client-autre` | `Demo-Autre-2` | CLIENT |
| `admin-demo` | `Demo-Admin-3` | ADMIN |

```bash
curl -s -X POST http://localhost:8080/auth/token \
  -H "Content-Type: application/json" \
  -d '{"clientId":"client-demo","clientSecret":"Demo-Client-1"}'
```

Puis : `-H "Authorization: Bearer <access_token>"`. Ne collez jamais un jeton dans un site en ligne.

### 6.8 Limites et passage en production

- Le secret JWT par défaut (`dev-secret-jwt-change-me-0123456789`) et la clé d'API par défaut (`dev-key-change-me`) sont **faits pour la démonstration** : l'orchestrateur affiche un avertissement au démarrage ; à remplacer par des secrets propres.
- Comptes déclarés dans les propriétés : en production, un annuaire ou un fournisseur d'identité.
- Pas de HTTPS : à placer derrière un proxy TLS.
- Pas de révocation de jeton ni de jeton de rafraîchissement.
- Limiteur en mémoire : non partagé entre plusieurs instances.
- La clé d'API est la même pour les 3 services (pas de clé par service).
- Chemin vers la production : OIDC avec Keycloak, **Authorization Code + PKCE** pour les utilisateurs, **Client Credentials** pour le service à service, jetons **RS256** vérifiés par la clé publique (JWKS).

Keycloak (OIDC) n'est pas réalisé : le projet utilise son propre émetteur de jetons. Ce serait la suite logique : l'orchestrateur n'aurait plus qu'à vérifier des jetons RS256 signés par Keycloak.
