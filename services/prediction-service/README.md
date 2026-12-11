# prediction-service

Demandes de prévision, résultats (+1 h, +6 h, +24 h avec intervalle conforme), planifications et évaluation des prévisions (PostgreSQL).
Le schéma est créé par Flyway (`src/main/resources/db/migration`).

## Lancer

Avec Docker (profil `core`, depuis la racine du dépôt) :

```bash
docker compose --profile core up -d prediction-service
```

En local (base `postgres-prediction` démarrée, JDK 21) :

```bash
./mvnw spring-boot:run
```

Le service écoute sur le port 8082. Santé : `GET /actuator/health`, métriques : `GET /actuator/prometheus`.

## Tester

Les tests utilisent Testcontainers (Docker requis) :

```bash
./mvnw verify
```
