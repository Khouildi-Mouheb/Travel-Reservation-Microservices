# 05. Démarrage

## 1. Avec Docker (recommandé)

Seul prérequis : Docker avec Compose.

```bash
docker compose up --build
```

Cette commande lance l'orchestrateur, Vol, Hôtel B, Paiement, PostgreSQL et MariaDB. Les tables se créent toutes seules.

| Commande | Effet |
| --- | --- |
| `docker compose down` | arrête tout, garde les données |
| `docker compose down -v` | arrête tout et **efface** les données |
| `docker compose logs -f orchestrateur` | affiche les journaux |

## 2. Réglages

À placer dans un fichier `.env` à côté de `docker-compose.yml` (ignoré par git) :

| Variable | Défaut | Rôle |
| --- | --- | --- |
| `PORT_ORCH`, `PORT_VOL`, `PORT_HOTEL`, `PORT_PAIEMENT` | 8080, 8081, 8082, 8083 | ports sur la machine |
| `HOTEL` | `robuste` | `simple` pour l'Hôtel A |
| `API_KEY` | `dev-key-change-me` | clé partagée entre les services |
| `JWT_SECRET` | valeur de démonstration | secret des jetons, 32 caractères au moins |
| `POSTGRES_PASSWORD`, `MARIADB_PASSWORD` | `orchestrateur`, `demo` | mots de passe des bases, lus à la première création |

Les valeurs par défaut servent à la démonstration. Ne versionnez jamais de vrais secrets.

## 3. Vérifier

```bash
curl http://localhost:8080/sante
```

Swagger UI : `http://localhost:<port>/swagger-ui.html` pour chaque service.

## 4. Comptes de démonstration

| Identifiant | Secret | Rôle |
| --- | --- | --- |
| `client-demo` | `Demo-Client-1` | CLIENT |
| `client-autre` | `Demo-Autre-2` | CLIENT |
| `admin-demo` | `Demo-Admin-3` | ADMIN |

```bash
curl -X POST http://localhost:8080/auth/token -H "Content-Type: application/json" \
  -d '{"clientId":"client-demo","clientSecret":"Demo-Client-1"}'
```

Les bases sont vides au départ : la collection Postman de l'orchestrateur crée un vol, une chambre et un compte, puis joue tous les cas.

## 5. Sans Docker

Il faut JDK 21, Maven 3.9 et PostgreSQL avec une base `orchestrateur_db` et un utilisateur `orchestrateur` (mot de passe `orchestrateur`, ou `DB_USER` et `DB_PASSWORD`). Un terminal par service :

```bash
cd vol-service && mvn spring-boot:run -Dspring-boot.run.profiles=h2
cd hotel-service-robuste && mvn spring-boot:run -Dspring-boot.run.profiles=h2
cd paiement-service && mvn spring-boot:run -Dspring-boot.run.profiles=h2
cd orchestrateur-service && mvn spring-boot:run
```

Le profil `h2` (base en mémoire) existe pour Vol, Hôtel et Paiement, pas pour l'orchestrateur.

## 6. Tests

```bash
cd orchestrateur-service && mvn test   # idem pour les autres services, sans base à installer
```

## 7. Dépannage

| Symptôme | Remède |
| --- | --- |
| `port is already allocated` | changer `PORT_*`, par exemple `PORT_VOL=18081` |
| Tous les séjours en 503 | regarder `/sante` ; vérifier que `API_KEY` est la même partout |
| Mot de passe de base refusé après un changement | le mot de passe est fixé à la première création : `docker compose down -v` (efface les données) |
| Jeton refusé après 15 minutes | en redemander un |
