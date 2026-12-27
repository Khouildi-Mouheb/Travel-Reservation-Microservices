# Projet « Réservation de séjours » (Tour Operator)

**Modules :** Services Web (M. Mohamed Ramzi Haddad) et SOA / architecture microservices
**École :** ENIT, Tunisie

## Groupe

| Membre |
| --- |
| Mouheb Khouildi |
| Lina Berez |
| Hazem Haddar |
| Heni Abid |


## Dépôt git

[https://github.com/Khouildi-Mouheb/Travel-Reservation-Microservices](https://github.com/Khouildi-Mouheb/Travel-Reservation-Microservices)

## Résumé

Application de réservation de séjours (vol, hôtel, paiement) faite de quatre microservices REST (Spring Boot 4, Java 21) : trois services métier sur MariaDB 10.4 et un orchestrateur sur PostgreSQL 17 qui les coordonne avec compensation en cas d'échec. Une deuxième version, plus simple, du service Hôtel permet de comparer deux niveaux de robustesse avec le même orchestrateur.

## Documents

| Sujet | Document |
| --- | --- |
| Noms du groupe et lien du dépôt | cette page et [README.md](../README.md) |
| Documentation des API de chaque microservice | [02-api/](02-api/) et les cinq `openapi.yaml` |
| Bonnes pratiques, patterns, codes HTTP | [03-bonnes-pratiques-et-codes-http.md](03-bonnes-pratiques-et-codes-http.md) |
| Patterns de l'orchestrateur (module SOA) | [04-orchestrateur-patterns-soa.md](04-orchestrateur-patterns-soa.md), [01-architecture.md](01-architecture.md) |
| Captures, graphiques et preuves | [06-tests-et-preuves.md](06-tests-et-preuves.md), [preuves/](preuves/), [captures/](captures/) |
| Procédure de mise en marche | [05-demarrage.md](05-demarrage.md) |
| Sécurité et tests | [03-bonnes-pratiques-et-codes-http.md](03-bonnes-pratiques-et-codes-http.md#6-sécurité), [06-tests-et-preuves.md](06-tests-et-preuves.md) |
