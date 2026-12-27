# 03. Bonnes pratiques, patterns et codes HTTP (services Vol, Hôtel et Paiement)

Bonnes pratiques REST, patterns et codes HTTP des services Vol, Hôtel et Paiement. Les références « ch. N » renvoient aux chapitres du cours Services Web.

## 1. Cours (Quarkus) et projet (Spring Boot)

Le cours illustre avec Quarkus ; le projet est en Spring Boot (notre choix).

| Cours (Quarkus) | Projet (Spring Boot) |
| --- | --- |
| Resource (`@Path`, `@GET`) | `@RestController` (paquet `controller`) |
| Service, Repository | `service`, `repository` (Spring Data JPA) |
| Bean Validation sur un DTO | records du paquet `dto`, annotations `jakarta.validation`, `@Valid` et `@Validated` |
| `ExceptionMapper` et problem+json | `@RestControllerAdvice` `GestionErreurs` et `ResponseStatusException` (RFC 9457, `instance` et `errors` ajoutés) |
| OpenTelemetry (`quarkus-opentelemetry`) | `spring-boot-starter-opentelemetry` (Micrometer Tracing) |
| SmallRye OpenAPI et Swagger UI | `openapi.yaml` écrit à la main (contract-first), affiché par **springdoc** (Swagger UI) |
| REST Client typé | `RestClient` encapsulé dans `ServiceClient` (orchestrateur) |
| OIDC / Keycloak, Access Token JWT | JWT HS256 émis et vérifié par l'orchestrateur (Spring Security) : limite par rapport à un vrai fournisseur OIDC |
| SmallRye Fault Tolerance (`@Retry`, `@CircuitBreaker`, `@Bulkhead`) | classes écrites à la main : `ServiceClient` (délais, retry) et `Disjoncteur` |
| `@QuarkusTest`, REST Assured, WireMock | `@SpringBootTest`, `MockMvc`, faux serveur HTTP, H2 |

## 2. Bonnes pratiques appliquées

Les trois services partagent le même modèle. La colonne « Vol / Hôtel B / Paiement » dit où c'est fait ; Hôtel A n'applique qu'une partie (voir § 4).

| Bonne pratique | Comment on l'applique | Où (classe, fichier) | Cours |
| --- | --- | --- | --- |
| URI = noms de ressources, sans verbe | `/api/v1/vols`, `/api/v1/chambres`, `/api/v1/reservations`, `/api/v1/comptes`, `/api/v1/transactions` ; actions en sous-ressources `/confirmations`, `/annulations`, `/debits`, `/credits` | `VolController`, `ChambreController`, `ReservationController`, `CompteController`, `TransactionController` | ch. 2 |
| Méthodes et sémantique (sûre / idempotente) | `GET` sûr ; `PUT` et `DELETE` idempotents ; `POST` rendu idempotent par `Idempotency-Key` | tableaux de [02-api/](02-api/) | ch. 2 |
| Statuts précis | 201 + `Location` à la création, 200 au rejeu, 409 conflit d'état, 422 clé réutilisée, 404, 400 | contrôleurs et services | ch. 2 |
| `Location` sur chaque 201 | `ResponseEntity.created(URI...)` | contrôleurs | ch. 2 |
| Validation des entrées | DTO et Bean Validation ; type, bornes et format vérifiés avant tout traitement ; 400 avec la liste `errors`, jamais 500 (voir § 7) | paquet `dto`, `GestionErreurs` | ch. 3 |
| Séparer API et base | aucune entité JPA dans les réponses : un DTO par corps, conversion écrite à la main (`XxxReponse.de(...)`) | paquet `dto` | ch. 3 |
| Versionnement | `/api/v1` devant toutes les routes métier (voir § 8) | contrôleurs, `openapi.yaml` | ch. 2 |
| Lecture et modification conditionnelles | `ETag`, `If-None-Match` (304), `If-Match` (412) (voir § 9) ; pas dans l'Hôtel A | `Etag`, `SejourController` | ch. 2 |
| Erreurs normalisées | `application/problem+json` avec `status`, `title`, `detail`, `instance`, et `errors` pour une validation | `GestionErreurs`, `ProblemeJson` | ch. 3 |
| Types de contenu | `consumes` / `produces` explicites ; 415 pour un mauvais `Content-Type`, 406 pour un `Accept` impossible | annotations de mapping, test `securiteEtTypesDeContenu` | ch. 1 |
| Pagination et filtres | `page` (défaut 0), `size` (défaut 20, maximum 100), filtres facultatifs, `X-Total-Count` | `lister(...)` des services | ch. 2 |
| **Idempotence** | clé obligatoire, stockée avec une **empreinte SHA-256** de la demande ; même clé et même demande : rejeu (200) ; même clé et autre demande : 422 ; deux demandes simultanées : l'unicité en base départage | `Empreinte`, `ReservationService.reserver`, `TransactionService` | ch. 4 |
| **Atomicité** | un seul `UPDATE` conditionnel, pas de lecture puis écriture | `VolRepository.retirerPlaces`, `CompteRepository.debiter` | ch. 3 |
| Gestion du temps | `Clock` injecté, dates en UTC, expiration automatique des réservations | `ClockConfig`, `ExpirationTask` | ch. 4 |
| Simulation de lenteur et de pannes | `X-Simulate-Delay-Ms`, `X-Simulate-Status` (500, 503, 504), désactivée par défaut | `SimulationFilter` | ch. 6 |
| Traçabilité | `X-Correlation-ID` repris ou généré, mis dans le MDC et renvoyé ; aucun secret dans les logs ; numéros de compte masqués ; `traceId` et `spanId` OpenTelemetry dans chaque ligne (voir [04](04-orchestrateur-patterns-soa.md)) | `CorrelationFilter`, `Masque` | ch. 6 |
| Sécurité | clé d'API en temps constant, 401 + `WWW-Authenticate: ApiKey` | `ApiKeyFilter` | ch. 5 |
| Contrat | `openapi.yaml` 3.1.1 écrit à la main, **validé par un outil**, et Swagger UI | `static/openapi.yaml`, `DocumentationTest` | ch. 3 |
| Tests | nominal et erreurs, concurrence, horloge simulée | [06-tests-et-preuves.md](06-tests-et-preuves.md) | ch. 6 |

## 3. Codes HTTP utilisés

| Code | Quand, dans ces services | Exemple réel |
| --- | --- | --- |
| **200** | Lecture, modification, **rejeu** d'une demande déjà traitée, confirmation ou annulation (même répétée) | `POST /api/v1/reservations` avec la même clé : 200, même `id` |
| **201** | Création ; toujours avec `Location` | `POST /api/v1/vols`, `POST /api/v1/reservations`, `POST .../debits` |
| **202** | Orchestrateur : traitement non terminé (`EN_COURS`, `A_VERIFIER`, `COMPENSATION_INCOMPLETE`) | paiement dont la réponse est perdue |
| **204** | Suppression réussie | `DELETE /api/v1/vols/{id}` |
| **304** | `If-None-Match` égal à l'`ETag` actuel ; sans corps | `GET /api/v1/comptes/{numero}` inchangé |
| **400** | Corps, paramètre ou en-tête invalide ou manquant ; type faux ; dates invalides | `"montant":"10"` (texte) ; `Idempotency-Key` absente |
| **401** | Pas de clé d'API (services) ou pas de jeton valide (orchestrateur) ; avec `WWW-Authenticate` | requête sans `X-API-Key` |
| **403** | Authentifié mais interdit : séjour d'un autre client ; administrateur qui crée un séjour | `GET /api/v1/sejours/{id}` avec le jeton d'un autre client |
| **404** | Ressource inexistante | `GET /api/v1/vols/999999` |
| **406** | `Accept` impossible à satisfaire | `Accept: application/xml` |
| **409** | Conflit avec l'**état** : plus de stock, nuit complète, solde insuffisant, transition interdite, suppression bloquée | `Plus assez de places disponibles` |
| **412** | `If-Match` périmé : la ressource a changé depuis la lecture | `PUT /api/v1/comptes/{numero}` avec un ancien `ETag` |
| **415** | `Content-Type` non supporté | corps `text/plain` |
| **422** | Demande bien formée mais **contenu incohérent** : même clé d'idempotence, demande différente | même clé, `"nombre":2` au lieu de 1 |
| **503** | Service indisponible ; avec `Retry-After` | hôtel arrêté ; panne simulée |

Les distinctions à retenir :

- **401 ou 403 ?** 401 : on ne sait pas qui vous êtes (pas de clé, jeton absent ou invalide). 403 : on sait qui vous êtes, mais vous n'avez pas le droit (séjour d'un autre client, rôle insuffisant).
- **400 ou 422 ?** 400 : la requête est mal formée ou une valeur est invalide (forme). 422 : elle est bien formée mais incohérente avec une règle d'idempotence (même clé, autre contenu).
- **409 ou 422 ?** 409 : la demande est valide mais **l'état actuel** l'empêche (plus de places). 422 : c'est la demande elle-même qui contredit la précédente.
- **409 ou 412 ?** 409 : l'état métier refuse l'action. 412 : l'action serait peut-être possible, mais le client a décidé à partir d'une version périmée ; il doit relire.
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
| `ETag` et `If-Match` | non | oui |
| `X-Correlation-ID` | non | oui |
| Trace OpenTelemetry | oui | oui |
| Erreurs | `application/problem+json` avec `errors` | identique |
| OpenAPI et Swagger UI | oui | oui |
| Tests | 63 | 86 |

**Ce que la comparaison démontre**, avec la preuve exécutée ([scenarios.txt](preuves/scenarios.txt), scénario (k)) :

| Même clé `Idempotency-Key` envoyée deux fois | Hôtel A | Hôtel B |
| --- | --- | --- |
| 1re requête | 201, nouvelle réservation | 201, nouvelle réservation |
| 2e requête | **201, une seconde réservation**, stock décrémenté deux fois (5 → 3) | **200, la même réservation**, stock inchangé |

Conséquence : une nouvelle tentative de l'orchestrateur après un timeout est **sans danger avec B** et **dangereuse avec A**. L'orchestrateur est conçu pour B.

## 5. Écarts assumés par rapport au cours

| Écart | Explication |
| --- | --- |
| `If-Match` facultatif | un client qui ne l'envoie pas garde le comportement simple ; les `UPDATE` conditionnels protègent toujours le stock et le solde |
| Pas d'`ETag` dans l'Hôtel A | garanties réduites, pour la comparaison |
| Pagination par page et taille, pas par curseur | suffisant pour les volumes du projet |
| Authentification par JWT local, pas OIDC | voir § 6 |

## 6. Sécurité

Mécanismes de sécurité du projet (chapitre 5 du cours). Les valeurs données sont des valeurs de **démonstration** ; aucun secret réel n'est dans le dépôt. Preuves : tests `securite` et `connexion` de `SejourTest`, et [orchestrateur.txt](preuves/orchestrateur.txt).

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
    C->>O: POST /api/v1/auth/token
    O-->>C: 200 access_token (JWT, 15 min)
    C->>O: POST /api/v1/sejours (Bearer)
    O->>O: vérifier signature, iss, exp, rôle
    O->>S: appels avec X-API-Key
    S-->>O: réponses
    O-->>C: 201, 409 ou 503
```

### 6.3 Mécanismes

| Mécanisme | Où | Détail |
| --- | --- | --- |
| Clé d'API `X-API-Key` | Vol, Hôtel, Paiement | comparée en temps constant ; 401 + `WWW-Authenticate: ApiKey` ; les pages de documentation en sont exemptées |
| JWT HS256 | orchestrateur, `/api/v1/sejours` | `SecurityConfig` et `Jetons` (Spring Security) ; 401 + `WWW-Authenticate: Bearer error="invalid_token"` |
| Rôles `CLIENT` / `ADMIN` | `SecurityConfig` | voir matrice § 6.5 |
| Contrôle de propriétaire | `SejourController.lire` | 403 si le séjour appartient à un autre client |
| Mots de passe en BCrypt | `Jetons` | les propriétés ne contiennent que des empreintes |
| Identifiants inconnus ou faux | `/api/v1/auth/token` | **même** message et même 401 (« Identifiants invalides ») ; une empreinte factice est calculée pour un client inconnu afin d'égaliser le temps |
| Jeton non mis en cache | `/api/v1/auth/token` | `Cache-Control: no-store` |
| Validation des entrées | DTO et Bean Validation dans les cinq projets | types, bornes et formats ; clé d'idempotence de 100 caractères au plus (90 pour l'orchestrateur) |
| HTTPS | profil `tls`, les cinq projets | voir § 6.9 |
| Erreurs sans fuite | `GestionErreurs` | pas de trace ni de détail interne |
| Pas de secret dans les journaux | tous | jetons jamais écrits ; numéros de compte masqués côté Paiement |
| Clé de service sortante | orchestrateur | `services.api-key` |

### 6.4 Contenu d'un jeton

Exemple de **démonstration** (valeurs inventées, signature absente) :

```json
{
  "iss": "tour-operator-orchestrateur",
  "sub": "client-demo",
  "iat": 1798368000,
  "exp": 1798368900,
  "roles": ["CLIENT"]
}
```

| Claim | Sens |
| --- | --- |
| `iss` | émetteur : doit être exactement `tour-operator-orchestrateur` |
| `sub` | identifiant du client ; sert au contrôle de propriétaire |
| `iat` | date d'émission |
| `exp` | expiration (15 min = 900 s) |
| `roles` | rôles connus uniquement (`CLIENT`, `ADMIN`) |

Contrôles faits à chaque requête sur `/api/v1/sejours` : algorithme exactement HS256 (un jeton sans signature ou avec un autre algorithme est refusé), signature, `iss`, `exp` (60 s de tolérance d'horloge). Un échec renvoie 401 ; un rôle insuffisant, 403.

### 6.5 Matrice d'autorisation

| Route | Sans jeton | CLIENT | ADMIN |
| --- | --- | --- | --- |
| `POST /api/v1/auth/token` | public | | |
| `GET /sante` | public | | |
| `GET /api/v1/metriques` | 401 | **403** | 200 |
| `POST /api/v1/sejours` | 401 | 201 / 200 / 202 / 409 / 503 | **403** (un administrateur ne crée pas de séjour) |
| `GET /api/v1/sejours` | 401 | ses séjours seulement | tous |
| `GET /api/v1/sejours/{id}` et `/journal` | 401 | 200 si c'est le sien, sinon **403** | 200 |
| `POST /api/v1/sejours/{id}/annulations` | 401 | le sien, sinon **403** | autorisé |

Exemples : sans jeton, 401 avec `WWW-Authenticate: Bearer` ; jeton de `client-autre` sur le séjour de `client-demo`, 403.

### 6.6 Menaces et parades (vocabulaire OWASP API)

| Menace | Parade dans le projet |
| --- | --- |
| Accès à l'objet d'un autre (BOLA) | contrôle de propriétaire : 403 |
| Jeton falsifié, `alg=none` | algorithme et signature vérifiés ; test `securite` |
| Jeton volé | durée courte (15 min) ; HTTPS avec le profil `tls` ; **pas de révocation** (limite) |
| Force brute sur `/api/v1/auth/token` | message identique, BCrypt ; **pas de limitation des tentatives** (limite) |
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
curl -s -X POST http://localhost:8080/api/v1/auth/token \
  -H "Content-Type: application/json" \
  -d '{"clientId":"client-demo","clientSecret":"Demo-Client-1"}'
```

Puis : `-H "Authorization: Bearer <access_token>"`. Ne collez jamais un jeton dans un site en ligne.

### 6.8 Limites et passage en production

- Le secret JWT par défaut (`dev-secret-jwt-change-me-0123456789`) et la clé d'API par défaut (`dev-key-change-me`) sont **faits pour la démonstration** ; à remplacer par des secrets propres.
- Comptes déclarés dans les propriétés : en production, un annuaire ou un fournisseur d'identité.
- HTTP par défaut ; le profil `tls` utilise un certificat auto-signé. En production : un certificat d'une autorité reconnue, souvent posé sur un proxy.
- Pas de révocation de jeton ni de jeton de rafraîchissement.
- Pas de limitation des tentatives de connexion : à confier à une passerelle ou au fournisseur d'identité.
- Le propriétaire d'un compte de paiement n'est pas vérifié : un client peut indiquer le compte d'un autre.
- La clé d'API est la même pour les 3 services (pas de clé par service).
- Chemin vers la production : OIDC avec Keycloak, **Authorization Code + PKCE** pour les utilisateurs, **Client Credentials** pour le service à service, jetons **RS256** vérifiés par la clé publique (JWKS).

### 6.9 HTTPS (profil `tls`)

| Point | Choix |
| --- | --- |
| Certificat | auto-signé, 365 jours, pour `localhost`, `127.0.0.1` et les noms Docker ; créé par `tls/generer-certificat` |
| Secrets | la clé privée et le mot de passe ne sont **jamais** dans le dépôt (`certs/` et `*.p12` ignorés) ; mot de passe lu dans `TLS_PASSWORD` |
| Appels de l'orchestrateur | en `https`, en faisant confiance à **ce seul** certificat ; la vérification n'est jamais désactivée |

**Ce que TLS protège** : la confidentialité et l'intégrité des échanges (jeton, clé d'API, données) et l'identité du serveur. **Ce qu'il ne protège pas** : un jeton volé sur le poste du client, un droit mal contrôlé, les données en base. Preuve : [tls.txt](preuves/tls.txt).

Keycloak (OIDC) n'est pas réalisé : le projet utilise son propre émetteur de jetons. Ce serait la suite logique : l'orchestrateur n'aurait plus qu'à vérifier des jetons RS256 signés par Keycloak.

## 7. Validation des entrées

Deux niveaux, dans cet ordre :

1. **La forme** (types, bornes, formats) : annotations sur les DTO, vérifiées avant d'entrer dans le service. Réponse 400 avec `errors`.
2. **Le métier** (stock, solde, dates passées, expiration, `depart` différent de `arrivee`) : dans le service. Réponse 400, 409 ou 422 avec un `detail`.

Exemple réel ([validation.txt](preuves/validation.txt)) :

```
POST http://localhost:18081/api/v1/vols
{"numeroVol":"","depart":"Tunis","arrivee":"Paris","dateDepart":"2027-07-14T08:30:00Z","nombreTotal":0,"prix":-1}
HTTP 400
{"detail":"La demande contient des champs invalides","instance":"/api/v1/vols","status":400,"title":"Bad Request","errors":[{"field":"nombreTotal","message":"doit être supérieur ou égal à 1"},{"field":"numeroVol","message":"ne doit pas être vide"},{"field":"prix","message":"doit être supérieur à 0"}]}
```

| Cas | Réponse |
| --- | --- |
| Règles non respectées | un élément de `errors` par règle, tous les champs d'un coup |
| Mauvais type (`"2"` au lieu de `2`, date illisible) | `errors` avec le premier champ illisible : la lecture du JSON s'arrête là |
| JSON illisible ou absent | 400 avec `detail`, sans `errors` |
| Paramètre d'URL invalide (`size=500`) | même format, `field` = nom du paramètre |

**Pourquoi un DTO et pas l'entité ?** L'entité décrit la table, le DTO décrit le contrat. On peut changer l'une sans casser l'autre, et un client ne peut ni lire ni envoyer un champ interne, comme l'`empreinte`.

Dans Vol, Hôtel B et Paiement, l'empreinte d'idempotence est calculée sur les champs du DTO dans un ordre fixe : l'ordre des champs JSON ou `10` et `10.000` ne changent rien.

## 8. Versionnement

Toutes les routes métier commencent par `/api/v1`. Restent sans version : `/sante`, `/openapi.yaml`, `/swagger-ui.html` et `/swagger-ui/**`, `/v3/api-docs/**`.

| Changement | Nouvelle version ? |
| --- | --- |
| Ajouter une route, un champ de réponse, un champ d'entrée facultatif, un en-tête facultatif | non, compatible |
| Supprimer ou renommer un champ ou une route, changer un type, rendre un champ obligatoire, changer le sens d'un statut | oui, `/api/v2` à côté de `/api/v1` |

Idée non réalisée : prévenir les clients d'une ancienne version avec les en-têtes `Deprecation` et `Sunset`.

## 9. ETag et modification conditionnelle

**Le problème** : deux personnes lisent la même ressource, puis la modifient ; la seconde écrase la première sans le savoir.

**La solution** : chaque ressource a une colonne `version`, augmentée à chaque changement d'état. L'`ETag` vaut `"<id>-<version>"`.

| Ressource | Lecture | Modification avec `If-Match` |
| --- | --- | --- |
| Réservation (Vol, Hôtel B) | `GET /api/v1/reservations/{id}` | `/confirmations`, `/annulations` |
| Compte (Paiement) | `GET /api/v1/comptes/{numero}` | `PUT /api/v1/comptes/{numero}` |
| Séjour (orchestrateur) | `GET /api/v1/sejours/{id}` | `/annulations` |

- `If-None-Match` égal : **304** sans corps, le client garde sa copie.
- `If-Match` périmé : **412** « La ressource a été modifiée ». Le client relit, puis décide.
- La vérification est faite **dans l'`UPDATE`** (`WHERE id = ? AND version = ?`), pas par une lecture suivie d'une écriture : de deux demandes simultanées avec le même `ETag`, une seule passe.
- Un rejeu ne change pas la version. La version d'un séjour avance plusieurs fois pendant la réservation : sa valeur n'a pas de sens pour le client, seule l'égalité compte.

Extrait réel sur un compte :

```
GET /api/v1/comptes/E-1798403935
  -> HTTP 200   ETag: "E-1798403935-1"
GET /api/v1/comptes/E-1798403935 -H 'If-None-Match: "E-1798403935-1"'
  -> HTTP 304   ETag: "E-1798403935-1"
PUT /api/v1/comptes/E-1798403935 -H 'If-Match: "E-1798403935-1"'
  -> HTTP 200   ETag: "E-1798403935-2"
PUT /api/v1/comptes/E-1798403935 -H 'If-Match: "E-1798403935-1"'
  -> HTTP 412  {"detail":"La ressource a été modifiée","instance":"/api/v1/comptes/E-1798403935","status":412,"title":"Precondition Failed"}
```

Preuve : [etag.txt](preuves/etag.txt).
