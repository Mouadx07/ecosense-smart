# EcoSense Smart (SAI-4)

Plateforme microservices d'analyse de mesures environnementales : ingestion de mesures de capteurs,
prévision multivariée à +1 h, +6 h et +24 h par réseaux de neurones (GRU et Transformer temporel compact)
et détection d'alertes (dépassement de seuil, valeur atypique, alerte précoce, dérive d'un modèle).

Projet réalisé à l'EMSI dans le cadre du module « Projet Spring Boot – Architecture et conception
microservices ».

## Architecture

| Service | Rôle | Technologie | Port |
|---|---|---|---|
| `observation-service` | Capteurs, variables, mesures, import CSV | Spring Boot, PostgreSQL + TimescaleDB | 8081 |
| `prediction-service` | Demandes et planification des prévisions, archivage, évaluation | Spring Boot, PostgreSQL | 8082 |
| `environment-alert-service` | Règles et cycle de vie des alertes, diffusion temps réel (SSE) | Spring Boot, MongoDB | 8083 |
| `ai-inference` | Service des 6 modèles de prévision | Python, FastAPI, TensorFlow | 8000 (interne) |
| `api-gateway` | Point d'entrée unique, contrôle des jetons JWT | Spring Cloud Gateway | 8080 |
| `config-server` | Configuration centralisée (dépôt Git) | Spring Cloud Config | 8888 |
| `frontend` | Interface web (8 pages) | React, TypeScript, Vite | 5173 |

Infrastructure : Consul (découverte de services), Keycloak (OAuth2 / OpenID Connect), Apache Kafka
(événements `observation.ingested`, `prediction.created`, `alert.raised`), Prometheus, Grafana et Zipkin.

Stack : Java 21, Spring Boot 4.1, Spring Cloud 2025.1, Python 3.12, TensorFlow 2.21, Docker Compose.

## Modèles de prévision

Les modèles sont entraînés dans le notebook `notebooks/EcoSense_GRU_vs_Transformer_V3_1.ipynb`
(jeux UCI Air Quality et Jena Climate) et servis tels quels par `ai-inference`. Chaque modèle est livré
avec sa fiche technique (`metadata.json`) et un cas de test de parité qui garantit que le service
reproduit exactement les prévisions de l'entraînement. Détails : `models/README.md` et le rapport
`docs/dl/Rapport_DL_EcoSense_Smart_V3.pdf`.

## Démarrage

Prérequis : Docker Desktop (8 Go de mémoire alloués, machine de 16 Go). Pour développer hors
conteneurs : JDK 21, Node.js 24, Python 3.12.

```bash
cp .env.example .env
python tools/download_data.py           # jeux de données dans data/ (simulateur, import)
docker compose --profile all up -d      # tout le système, démarré dans l'ordre des dépendances
docker compose --profile all ps         # tous les conteneurs « healthy », kafka-init terminé (0)
```

Le premier lancement construit les images (une dizaine de minutes) ; ensuite le système est prêt
en 2 à 3 minutes. Profils : `core` (bases, Kafka, Consul, Keycloak, serveur de configuration,
passerelle, microservices, ai-inference), `obs` (Prometheus, Grafana, Zipkin), `all` (`core` +
`obs` + application web servie par nginx).

```bash
docker compose --profile all down       # arrêt, données conservées
docker compose --profile all down -v    # arrêt et suppression des données
```

| Interface | Adresse |
|---|---|
| Application web | http://localhost:5173 |
| API (Swagger, via la passerelle) | http://localhost:8080 |
| Keycloak | http://localhost:8180 |
| Serveur de configuration | http://localhost:8888 |
| Consul | http://localhost:8500 |
| Prometheus | http://localhost:9090 |
| Grafana (`admin`/`admin`) | http://localhost:3000 |
| Zipkin | http://localhost:9411 |

Les ports ne sont publiés que sur `127.0.0.1` : la pile n'est pas accessible depuis le réseau local.

Les services sont aussi joignables directement : observation-service 8081, prediction-service 8082,
environment-alert-service 8083 ; bases PostgreSQL 5433 (observations) et 5434 (prédictions),
MongoDB 27017, Kafka 9092. Les ports se règlent dans `.env`, sauf celui de l'application web
(5173, déclaré dans Keycloak et dans la configuration CORS de la passerelle).

Le realm `ecosense` est importé au démarrage de Keycloak (`infra/keycloak/ecosense-realm.json`).
Comptes de démonstration : `viewer`/`viewer`, `analyst`/`analyst`, `admin`/`admin`
(ADMIN inclut ANALYST, qui inclut VIEWER). Le simulateur utilise le client `ecosense-simulator`
(rôle SENSOR) et prediction-service le client `ecosense-service` (rôle SERVICE) ; leurs secrets
de développement sont dans `.env`. `ai-inference` n'a pas de port publié : il n'est joignable que
depuis le réseau interne, sans authentification.

Obtenir un jeton pour tester l'API :

```bash
curl -s -d grant_type=client_credentials -d client_id=ecosense-simulator \
  -d client_secret=simulator-dev-secret \
  http://localhost:8180/realms/ecosense/protocol/openid-connect/token
```

## Intégration et déploiement continus

Deux chaînes complémentaires, organisées par service (seuls les services modifiés sont testés, reconstruits
et redéployés ; une modification de `docker-compose.yml`, des contrats `api/` et `events/` ou de la
configuration partagée relance tout) :

- **GitHub Actions** (`.github/workflows/ci.yml`) : intégration continue dans le cloud à chaque push et pull
  request (tests Maven, pytest dans l'image d'inférence, tests et build du frontend, simulateur), plus une
  exécution complète hebdomadaire.
- **Jenkins** (`Jenkinsfile`, `infra/jenkins/`) : déploiement continu sur la machine Docker Desktop. Un push sur
  `main` arrive par webhook GitHub (via un domaine ngrok qui n'expose que `/github-webhook/`), Jenkins teste,
  construit les images étiquetées avec le SHA du commit, redéploie les conteneurs concernés, vérifie leur état
  de santé et renvoie le résultat sur le commit GitHub.
- **SonarQube** (`infra/sonarqube/`, http://localhost:9999, local uniquement) : chaque service modifié est analysé
  avec sa couverture de tests, et une *quality gate* en échec bloque le déploiement.

Le cloud suffit pour valider le code, mais seul un agent sur la machine cible peut redéployer la pile Docker
locale ; Jenkins tourne lui-même dans un conteneur configuré par code (Configuration as Code).

```bash
cp infra/jenkins/.env.example infra/jenkins/.env   # identifiants Jenkins et GitHub (non versionnés)
docker compose --profile cicd up -d sonarqube      # http://localhost:9999
bash infra/sonarqube/setup.sh                      # projets, webhook et jeton d'analyse (écrit dans ce .env)
docker compose --profile cicd up -d jenkins        # http://localhost:8090
```

## Structure du dépôt

| Dossier | Contenu |
|---|---|
| `services/` | Microservices métier et service d'inférence |
| `infra/` | Passerelle, serveur de configuration, Keycloak, Prometheus, Grafana, Jenkins, SonarQube |
| `frontend/` | Application web |
| `tools/` | Téléchargement des données, simulateur de capteurs |
| `api/` | Contrats OpenAPI 3.0 de chaque service |
| `events/` | Contrat AsyncAPI des événements Kafka |
| `models/` | Modèles entraînés et leurs fiches techniques |
| `notebooks/` | Étude comparative GRU vs Transformer |
| `docs/sprint1/` | Rapport du Sprint 1 : architecture microservices |
| `docs/sprint2/` | Rapport du Sprint 2 : conception détaillée (BPMN, UML, modèles de données) |
| `docs/dl/` | Rapport de l'étude Deep Learning |

Les sources des diagrammes sont versionnées : PlantUML dans `docs/sprint2/uml/`, BPMN 2.0 dans
`docs/sprint2/bpmn/` (lisibles sur https://demo.bpmn.io), schémas de bases dans `docs/sprint2/data/`.

## Équipe

Mohammed Amine NABIL · Zakaria LAALYEJ · Mouad HANDAJI

Encadrement : Pr. Mohammed Lachgar · Pr. Oumayma Oudghiri
