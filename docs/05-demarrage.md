# 05. Démarrage de tous les microservices

Comment lancer l'ensemble des microservices, les configurer et les tester.

## 1. Prérequis

| Outil | Version | Remarque |
| --- | --- | --- |
| JDK | 21 | testé avec Temurin 21.0.13 |
| Maven | 3.9 | testé avec 3.9.9 |
| MariaDB | 10.4 ou plus | facultatif : le profil `h2` suffit pour une démonstration |
| curl | récent | pour les scripts |
| Node + newman | facultatif | pour rejouer les collections Postman |

## 2. Ports

| Service | Port par défaut | Variable du script |
| --- | --- | --- |
| orchestrateur-service | 8080 | `PORT_ORCH` |
| vol-service | 8081 | `PORT_VOL` |
| hotel-service (A **ou** B) | 8082 | `PORT_HOTEL` |
| paiement-service | 8083 | `PORT_PAIEMENT` |

Si un port est déjà pris, changez-le : `PORT_VOL=18081 PORT_HOTEL=18082 ./scripts/demarrer-tout.sh`. Les scripts n'arrêtent jamais un programme qu'ils n'ont pas lancé.

## 3. Variables d'environnement

| Variable | Défaut (démonstration) | Rôle |
| --- | --- | --- |
| `API_KEY` | `dev-key-change-me` | clé exigée par Vol, Hôtel et Paiement |
| `SERVICE_API_KEY` | = `API_KEY` | clé envoyée par l'orchestrateur ; **doit être égale** à `API_KEY` |
| `JWT_SECRET` | `dev-secret-jwt-change-me-0123456789` | secret HS256 (32 octets minimum) ; un avertissement s'affiche si c'est la valeur par défaut |
| `JWT_TTL_SECONDS` | 900 | durée du jeton |
| `AUTH_MAX_FAILURES` / `AUTH_WINDOW_SECONDS` | 5 / 60 | limitation des tentatives de connexion |
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD` | `localhost`, 3306, base du service, `root`, vide | accès MariaDB |
| `SERVER_PORT` | selon le service | port d'écoute |
| `VOL_URL`, `HOTEL_URL`, `PAIEMENT_URL` | `http://localhost:8081`, `:8082`, `:8083` | adresses vues par l'orchestrateur |
| `HTTP_CONNECT_TIMEOUT_MS`, `HTTP_READ_TIMEOUT_MS` | 1000, 3000 | délais |
| `RETRY_MAX_ATTEMPTS`, `RETRY_BASE_DELAY_MS` | 3, 200 | nouvelles tentatives |
| `BREAKER_FAILURE_THRESHOLD`, `BREAKER_OPEN_SECONDS` | 5, 20 | disjoncteur |
| `BULKHEAD_MAX_CONCURRENT` | 10 | cloisonnement |
| `DEADLINE_SECONDS` | 120 | échéance d'un séjour |
| `RECONCILIATION_INTERVAL_MS`, `RECONCILIATION_STALE_SECONDS` | 30000, 150 | reprise |
| `VOL_TTL_SECONDS`, `HOTEL_TTL_SECONDS` | 600 | durée d'une réservation provisoire |
| `*_SIMULATION_ENABLED` | `false` | autorise `X-Simulate-*` |

**Ne mettez jamais de vrais secrets dans un fichier versionné.** Les valeurs ci-dessus sont des valeurs de démonstration.

## 4. Comptes de démonstration (orchestrateur)

Valeurs de **démonstration** uniquement ; les propriétés ne contiennent que des empreintes BCrypt.

| Identifiant | Secret | Rôle |
| --- | --- | --- |
| `client-demo` | `Demo-Client-1` | CLIENT |
| `client-autre` | `Demo-Autre-2` | CLIENT |
| `admin-demo` | `Demo-Admin-3` | ADMIN |

Obtenir un jeton :

```bash
curl -s -X POST http://localhost:8080/auth/token \
  -H "Content-Type: application/json" \
  -d '{"clientId":"client-demo","clientSecret":"Demo-Client-1"}'
```

## 5. Option 1 : démarrage automatique (recommandée)

```bash
./scripts/demarrer-tout.sh --profil h2 --hotel robuste
```

| Option | Valeurs | Défaut |
| --- | --- | --- |
| `--profil` | `h2` (mémoire) ou `mariadb` | `h2` |
| `--hotel` | `robuste` (B) ou `simple` (A) | `robuste` |
| `--sans-build` | réutilise les jars déjà construits | |

Le script construit les jars, lance les 4 services dans l'ordre vol, hôtel, paiement, orchestrateur, attend que chacun réponde, et note logs et identifiants de processus dans `scripts/run/`. Arrêt : `./scripts/arreter-tout.sh`.

Avec MariaDB, lancez-la d'abord (les bases se créent seules, les tables viennent de `schema.sql`) :

```bash
docker run -d --name tour-operator-mariadb -p 127.0.0.1:3306:3306 \
  -e MARIADB_ALLOW_EMPTY_ROOT_PASSWORD=1 mariadb:10.4
./scripts/demarrer-tout.sh --profil mariadb
```

## 6. Option 2 : démarrage à la main

Un terminal par service, dans l'ordre :

```bash
cd vol-service && mvn spring-boot:run -Dspring-boot.run.profiles=h2
cd hotel-service-robuste && mvn spring-boot:run -Dspring-boot.run.profiles=h2
cd paiement-service && mvn spring-boot:run -Dspring-boot.run.profiles=h2
cd orchestrateur-service && mvn spring-boot:run -Dspring-boot.run.profiles=h2
```

Pour l'hôtel A, remplacez par `hotel-service-simple`. **Ne lancez pas A et B ensemble** : ils partagent le port 8082 (A utilise sa propre base `hotel_simple_db`, donc pas de conflit de tables).

## 7. Vérifier que tout fonctionne

```bash
curl -s http://localhost:8080/sante
curl -s -o /dev/null -w "%{http_code}\n" http://localhost:8081/openapi.yaml
```

Swagger UI : `http://localhost:<port>/swagger-ui/index.html` (8080 orchestrateur, 8081 vol, 8082 hôtel, 8083 paiement). Les pages de documentation n'exigent pas de clé.

## 8. Tests et scénarios

```bash
cd vol-service && mvn test        # idem pour les 4 autres projets
./scripts/scenarios.sh principal   # puis panne, comparaison
./scripts/exemples-api.sh
```

Les sorties sont écrites dans `docs/preuves/`. Les collections Postman sont dans `*/postman/`.

## 9. Dépannage

| Symptôme | Cause probable | Remède |
| --- | --- | --- |
| `Address already in use` | port pris | changer `PORT_*` |
| 401 entre services | `SERVICE_API_KEY` différente de `API_KEY` | les rendre égales |
| `Access denied` MariaDB | mauvais `DB_USER` / `DB_PASSWORD` | corriger, ou profil `h2` |
| Orchestrateur 503 | un service en aval arrêté ou disjoncteur ouvert | relancer le service, attendre 20 s |
| 429 sur `/auth/token` | 5 échecs en 60 s | attendre la valeur de `Retry-After` |
| Jeton refusé après un moment | durée de 900 s écoulée | redemander un jeton |
