# observation-service

Gestion des stations, capteurs et variables, et stockage des mesures (PostgreSQL + TimescaleDB).
Le schéma est créé par Flyway (`src/main/resources/db/migration`).

## Lancer

Avec Docker (profil `core`, depuis la racine du dépôt) :

```bash
docker compose --profile core up -d observation-service
```

En local (base `postgres-observation` démarrée, JDK 21) :

```bash
./mvnw spring-boot:run
```

Le service écoute sur le port 8081. Santé : `GET /actuator/health`, métriques : `GET /actuator/prometheus`.

## Tester

Les tests utilisent Testcontainers (Docker requis) :

```bash
./mvnw verify
```

Le rapport de couverture JaCoCo est écrit dans `target/site/jacoco/index.html`.
