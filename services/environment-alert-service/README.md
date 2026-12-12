# environment-alert-service

Règles d'alerte, évaluation des observations et des prévisions, cycle de vie des alertes (MongoDB).
Les collections et index sont décrits dans `docs/sprint2/data/alert_db.mongo.js` et recréés au démarrage
à partir des annotations des documents.

## Lancer

Avec Docker (profil `core`, depuis la racine du dépôt) :

```bash
docker compose --profile core up -d environment-alert-service
```

En local (base `mongo` démarrée, JDK 21) :

```bash
./mvnw spring-boot:run
```

Le service écoute sur le port 8083. Santé : `GET /actuator/health`, métriques : `GET /actuator/prometheus`.

## Tester

Les tests utilisent Testcontainers (Docker requis) :

```bash
./mvnw verify
```

## Règles par défaut

Au démarrage, si la collection `alert_rules` est vide, les règles de `alert.default-rules`
(`infra/config-repo/environment-alert-service.yml`, seuils issus des `metadata.json` des modèles) sont créées.
