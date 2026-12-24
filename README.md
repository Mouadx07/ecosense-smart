# EcoSense Smart

**Event-driven microservices for environmental forecasting and early warning**

[![CI](https://github.com/Mouadx07/ecosense-smart/actions/workflows/ci.yml/badge.svg)](https://github.com/Mouadx07/ecosense-smart/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
![Java 21](https://img.shields.io/badge/Java-21-437291?logo=openjdk&logoColor=white)
![Spring Boot 4.1](https://img.shields.io/badge/Spring_Boot-4.1-6DB33F?logo=springboot&logoColor=white)
![Python 3.12](https://img.shields.io/badge/Python-3.12-3776AB?logo=python&logoColor=white)
![React 19](https://img.shields.io/badge/React-19-20232A?logo=react&logoColor=61DAFB)
![Docker Compose](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)

![Map of the stations with the current CO level, the risk at +6 h and the forecast](docs/images/map.png)

EcoSense Smart stores hourly measurements from environmental stations, forecasts them 1, 6 and 24 hours ahead with
GRU and Transformer networks, and raises alerts, including a warning when a threshold is likely to be crossed in six
hours. The whole platform starts on one machine with Docker Compose.

It works with two public datasets: UCI Air Quality (CO, NOx, benzene and other variables) and Jena Climate (temperature,
pressure, humidity and other variables). A simulator replays them as if they came from real sensors.

## Table of contents

- [Features](#features)
- [Software architecture](#software-architecture)
- [Technical stack](#technical-stack)
- [Getting started](#getting-started)
- [Usage](#usage)
- [Demo video](#demo-video)
- [Screenshots](#screenshots)
- [API documentation](#api-documentation)
- [Forecasting models](#forecasting-models)
- [Tests and continuous delivery](#tests-and-continuous-delivery)
- [Project structure](#project-structure)
- [Known limitations](#known-limitations)
- [Contributing](#contributing)
- [Authors and contact](#authors-and-contact)
- [Acknowledgements](#acknowledgements)
- [License](#license)

## Features

- **Ingestion:** measurements by REST or CSV import, with range checks and missing-value flags.
- **Forecasts:** on request or on a schedule, with a 90 % interval and the probability of exceeding the threshold at +6 h.
- **Four alert rules:** threshold crossed, abnormal value, early warning and model drift. Rules are edited in the interface.
- **Live interface:** map, forecasts, alerts, models, sensors, rules, administration and a view of the platform itself.
  Alerts reach the browser without a refresh.
- **Fault tolerance:** a stopped alert service catches up on its Kafka events when it restarts, and a circuit breaker
  isolates the inference service when it fails.
- **Security:** Keycloak sign-in (OAuth2 / OpenID Connect) and one role per use: viewer, analyst, administrator, sensor.
- **Observability:** metrics in Prometheus and Grafana, distributed traces in Zipkin.

## Software architecture

![Architecture: gateway, three Spring Boot services, inference service, Kafka and shared infrastructure](docs/images/architecture.png)

1. A sensor sends its measurements to the gateway, which checks its token.
2. `observation-service` stores them, then publishes `observation.ingested`.
3. To make a forecast, `prediction-service` reads the recent window of measurements.
4. It calls `ai-inference`, which runs the chosen model.
5. The forecast is archived, then `prediction.created` is published.
6. `environment-alert-service` applies its rules to both events and publishes `alert.raised`.
7. Alerts are pushed to the browser through the gateway (Server-Sent Events).

| Service | Responsibility | Technology | Port |
|---|---|---|---|
| `observation-service` | Sensors, variables, measurements, CSV import | Spring Boot, PostgreSQL + TimescaleDB | 8081 |
| `prediction-service` | Forecast requests and schedules, archive, evaluation | Spring Boot, PostgreSQL | 8082 |
| `environment-alert-service` | Rules, alert life cycle, live streams | Spring Boot, MongoDB | 8083 |
| `ai-inference` | Serves the six trained models | FastAPI, TensorFlow | internal |
| `api-gateway` | Single entry point, JWT check, platform status | Spring Cloud Gateway | 8080 |
| `config-server` | Shared configuration, read from Git | Spring Cloud Config | 8888 |
| `frontend` | Web interface | React, TypeScript, nginx | 5173 |

Each business service owns its database and never reads another one.

## Technical stack

| Area | Tools |
|---|---|
| Services | Java 21, Spring Boot 4.1, Spring Cloud 2025.1, Resilience4j, Python 3.12, FastAPI |
| Models | TensorFlow 2.21, Keras 3 |
| Interface | React 19, TypeScript 5.9, Vite |
| Data and events | PostgreSQL 16, TimescaleDB, MongoDB 7, Apache Kafka |
| Infrastructure | Docker Compose, Consul, Keycloak, Prometheus, Grafana, Zipkin |
| Quality and delivery | JUnit, pytest, Vitest, GitHub Actions, Jenkins, SonarQube |

## Getting started

### Prerequisites

- Git
- Docker with Docker Compose, with at least 8 GB of memory given to Docker (16 GB machine recommended)
- Python 3.12, for the dataset download and the sensor simulator (no package to install)

To work on the code outside containers, add JDK 21 and Node.js 24.

### Installation

1. Clone the repository. Use `git clone`, not the ZIP archive: the configuration server reads its files from Git.

   ```bash
   git clone https://github.com/Mouadx07/ecosense-smart.git
   cd ecosense-smart
   ```

2. Create the settings file and download the datasets.

   ```bash
   cp .env.example .env
   python tools/download_data.py
   ```

3. Start the platform. The first start builds the images and takes about ten minutes; the next ones take two to three.

   ```bash
   docker compose --profile all up -d
   docker compose --profile all ps
   ```

   Wait until every container is `healthy`. `kafka-init` stops by itself with code 0, which is normal.

4. Open http://localhost:5173 and sign in.

   | Account | Password | Can |
   |---|---|---|
   | `viewer` | `viewer` | read |
   | `analyst` | `analyst` | also request forecasts and acknowledge alerts |
   | `admin` | `admin` | also edit rules and sensors, and see the platform page |

The accounts and secrets of `.env.example` are for local use only. Every port is published on `127.0.0.1`, so the
platform cannot be reached from the network.

To stop it:

```bash
docker compose --profile all down       # keeps the data
docker compose --profile all down -v    # deletes the data
```

### Addresses

| Tool | Address |
|---|---|
| Web interface | http://localhost:5173 |
| API gateway | http://localhost:8080 |
| Keycloak | http://localhost:8180 |
| Consul | http://localhost:8500 |
| Grafana (`admin` / `admin`) | http://localhost:3000 |
| Prometheus | http://localhost:9090 |
| Zipkin | http://localhost:9411 |

## Usage

The database starts empty. Replay a real pollution episode of March 2005, one simulated hour every ten seconds:

```bash
python tools/simulator/simulate.py --scenario co-episode --speed 360 --gateway http://127.0.0.1:8080 --client-secret simulator-dev-secret
```

Then, in the interface:

1. On **Carte**, open station `AIRQ-01` and watch the CO level change.
2. On **Prévisions**, choose a model and request a forecast.
3. After about two minutes, CO passes 4.10 mg/m³ and an alert appears on **Alertes**.
4. On **Plateforme** (administrator), follow one forecast through the services.

To see how the platform reacts to a failure, stop a service and start it again:

```bash
docker compose stop environment-alert-service     # measurements are still accepted, events wait in Kafka
docker compose start environment-alert-service    # the late alerts appear

docker compose stop ai-inference                  # the circuit breaker opens, the rest keeps working
docker compose start ai-inference
```

The simulator has other scenarios and options: see [`tools/simulator/README.md`](tools/simulator/README.md).

## Demo video

The replay of a real CO peak, its early warning, the forecasts, and the recovery after an outage of the alert service.


https://github.com/user-attachments/assets/79e3c232-2046-4122-a97f-79271f2d48b7


## Screenshots

The interface is in French.

| Forecast with its 90 % interval | Early warning, confirmed six hours later |
|---|---|
| ![Forecast page](docs/images/forecast.png) | ![Detail of an early warning](docs/images/alert.png) |
| **Comparison of the models** | **State of the platform** |
| ![Models page](docs/images/models.png) | ![Platform page](docs/images/platform.png) |

## API documentation

Every service has an OpenAPI 3.0 contract in [`api/`](api), and the Kafka events have an AsyncAPI contract in
[`events/asyncapi.yaml`](events/asyncapi.yaml). To browse the contracts with Swagger UI:

```bash
docker compose -f docs/swagger/docker-compose.yml up -d     # http://localhost:8088
```

![Swagger UI showing the endpoints of a service](docs/images/swagger.png)

Main endpoints, all called through the gateway:

| Method and path | Use | Minimum role |
|---|---|---|
| `POST /api/observations` | Send a batch of measurements | SENSOR |
| `GET /api/observations/trends` | Aggregated history of a sensor | VIEWER |
| `POST /api/data/import` | Import a CSV file | ANALYST |
| `POST /api/predictions` | Request a forecast | ANALYST |
| `GET /api/predictions/{id}` | Read an archived forecast | VIEWER |
| `GET /api/alerts` | Search alerts | VIEWER |
| `PATCH /api/alerts/{id}/acknowledge` | Acknowledge an alert | ANALYST |
| `POST /api/alert-rules` | Create a rule | ADMIN |

[`docs/postman/`](docs/postman) contains a Postman collection that runs a complete scenario, from the sensor token to
the acknowledged alert.

## Forecasting models

Three models are served per dataset: a GRU, a compact Transformer with one attention block, and a multitask variant of
it. The table gives the mean absolute error on the test set, with the same 48-hour window for both models (mean of
three training runs). Lower is better.

| | CO +1 h | CO +6 h | CO +24 h | Temp. +1 h | Temp. +6 h | Temp. +24 h |
|---|---:|---:|---:|---:|---:|---:|
| GRU | **0.484** | 0.784 | 0.919 | 0.565 | 1.493 | 2.288 |
| Transformer | 0.550 | 0.900 | 0.841 | **0.491** | **1.415** | **2.270** |
| Last value repeated | 0.515 | 1.382 | **0.786** | 0.685 | 3.032 | 2.506 |
| Same hour, day before | 0.775 | **0.777** | **0.786** | 2.510 | 2.511 | 2.506 |

CO in mg/m³, temperature in °C. No model wins everywhere, and for CO at +24 h a simple reference does better than both.

The study is in [`notebooks/`](notebooks), and each model in [`models/`](models) comes with its card (variables, window,
normalisation, thresholds, test metrics).

## Tests and continuous delivery

![Pipeline: GitHub Actions tests in the cloud, Jenkins tests, analyses, builds and redeploys the changed services](docs/images/ci-cd.png)

Only the services that changed are tested, analysed and redeployed. **GitHub Actions** runs the tests on every push.
**Jenkins** then checks the SonarQube quality gate, builds the images, recreates the containers and reports the result
on the commit. A failed gate stops the deployment.

Run the tests by hand:

```bash
(cd services/observation-service && ./mvnw verify)    # same command for each Java service (Docker must be running)
(cd frontend && npm ci && npm test)
(cd tools/simulator && python -m unittest)
```

Jenkins and SonarQube are optional and run locally:

```bash
cp infra/jenkins/.env.example infra/jenkins/.env      # Jenkins and GitHub credentials, never committed
docker compose --profile cicd up -d sonarqube         # http://localhost:9999
bash infra/sonarqube/setup.sh                         # projects, webhook and analysis token
docker compose --profile cicd up -d jenkins           # http://localhost:8090
```

## Project structure

```text
ecosense-smart/
├── services/
│   ├── observation-service/          measurements and sensors
│   ├── prediction-service/           forecasts
│   ├── environment-alert-service/    rules and alerts
│   └── ai-inference/                 model serving
├── infra/
│   ├── api-gateway/                  single entry point
│   ├── config-server/                configuration server
│   ├── config-repo/                  configuration of the services
│   └── keycloak/ prometheus/ grafana/ jenkins/ sonarqube/
├── frontend/                         web interface
├── api/                              OpenAPI contracts
├── events/                           AsyncAPI contract
├── models/                           trained models and their cards
├── notebooks/                        GRU and Transformer study
├── tools/                            dataset download, sensor simulator
├── docs/                             reports, diagrams, Postman collection
└── docker-compose.yml
```

The three Spring Boot services share the same packages:

| Package | Content |
|---|---|
| `controller` | REST endpoints and roles |
| `service` | Business logic |
| `repository` | Database access |
| `entity` or `document` | Stored data |
| `messaging`, `event` | Kafka listeners, publishers and event types |
| `dto`, `mapper` | Objects exchanged by the API and their conversion |
| `config`, `exception` | Security, Kafka and error handling |

## Known limitations

- No physical sensor has been connected yet: the data are replayed.
- Each service, and Kafka, runs as a single instance on one machine.
- If Kafka is unreachable just after a measurement is saved, its event can be lost. An outbox table would solve this.
- The settings are meant for local use: no encryption between containers, and Keycloak in development mode.

## Contributing

1. Fork the repository and create a branch.
2. Make your change and add its tests. If an endpoint or an event changes, update its contract in `api/` or `events/`.
3. Check that the tests of the service pass.
4. Open a pull request that explains the change.

Bugs and questions are welcome in the [issues](https://github.com/Mouadx07/ecosense-smart/issues).

## Authors and contact

- Mouad HANDAJI ([@Mouadx07](https://github.com/Mouadx07)), mouad.handaji@emsi-edu.ma
- Mohammed Amine NABIL ([@Mamine197](https://github.com/Mamine197)),mohamedamine.nabil@emsi-edu.ma
- Zakaria LAALYEJ ([@Zakaria-Laalyej](https://github.com/Zakaria-Laalyej)),Zakaria.Laalyej@emsi-edu.ma

École Marocaine des Sciences de l'Ingénieur (EMSI), Marrakech, Morocco.

## Acknowledgements

We thank Pr. Mohamed Lachgar, who supervised this project, and Pr. Oumayma Ouedrhiri, who co-supervised it. The data come
from the [UCI Air Quality](https://archive.ics.uci.edu/dataset/360/air+quality) dataset and from the Jena weather station
of the Max Planck Institute for Biogeochemistry.

## License

Released under the [MIT License](LICENSE).
