# EcoSense Smart — measurements

All numbers below were measured on the machine described in §1 on 2026-12-21/22 (UTC), against the
Docker Compose stack started with `--profile all`, images rebuilt from commit `307d1de` (the after-fix cold starts of §2 use `e8e841e`). Every value comes
from a raw file in this folder; nothing is extrapolated. Scripts are in [`scripts/`](scripts/) and are run
from that folder (`python <script>.py …`), with the stack up and `.env` present.

Two series exist for the latency, resilience, throughput and recovery tests:

- **run 1**: on a warm stack (about 15–50 min after start). An unrelated `pytest -n 4` job from another
  project was running on the host from 23:26 UTC until some time between 00:05 and 00:12 UTC, and it
  overlapped these runs. The prediction
  latency series (23:21–23:22) ran before it started.
- **quiet**: repeated after the third cold start, with no other user workload on the host. The JVMs were
  fresher (a few minutes after start, plus 15 warm-up requests for the e2e test).

The quiet series is the reference. Run 1 is kept so the run-to-run spread is visible.

## 1. Machine and software

| | |
|---|---|
| Laptop | Dell Latitude 5430 |
| CPU | Intel Core i7-1265U, 10 cores (2P + 8E), 12 threads, 1.8 GHz base |
| RAM | 31.7 GiB |
| OS | Windows 11 Pro 10.0.26300 |
| Docker | Docker Desktop, engine 29.6.2 (client 29.6.2), Compose v5.3.1 |
| Docker VM | WSL2, kernel 6.18.33.2-microsoft-standard-WSL2, 12 vCPU, 15.47 GiB (16 605 904 896 B) |
| Client side | Python 3.14.0 (benchmark scripts), Playwright 1.66.1 + Microsoft Edge (screenshots) |

Memory limits are the `mem_limit` values of `docker-compose.yml` (column "limit" in §8).

## 2. Cold start

**Method.** `docker compose --profile all down` (named volumes kept, so the databases already hold data and
images are already built), then [`coldstart.py`](scripts/coldstart.py) runs `docker compose --profile all up -d`
and polls `docker compose ps -a --format json` every 0.5 s. A service counts as ready when it is `healthy`
(it has a healthcheck), `running` (no healthcheck: zipkin) or `exited 0` (kafka-init). Times are seconds
from the `up -d` call. Three runs before and three runs after the config-server fix (commit `e8e841e`), same
method and same machine. Raw files: [`raw-coldstart.txt`](raw-coldstart.txt) (before fix) and
[`raw-coldstart-after-fix.txt`](raw-coldstart-after-fix.txt) (after fix).

| | before fix (`307d1de`) | after fix (`e8e841e`) |
|---|---:|---:|
| **all services ready, median of 3** | **332.5 s** | **180.6 s** |
| runs | 318.1 / 332.5 / 336.7 s | 119.8 / 180.6 / 183.7 s |
| config-server ready | 232.6 / 241.0 / ≈185 ² s | 55.7 / 69.1 / 89.8 s |
| config-server restarts per start | 1 / 1 / 1 | 0 / 0 / 0 |

Per service:

| service | before 1 | before 2 | before 3 | after 1 | after 2 | after 3 |
|---|---:|---:|---:|---:|---:|---:|
| consul, postgres ×2, prometheus | 16.1 ¹ | 28.0–31.8 | 19.3 | 14.1 ¹ | 14.4–16.1 ¹ | 14.9 ¹ |
| mongo | 19.6 | 31.8 | 21.8 | 15.3 | 16.1 | 17.5 |
| grafana | 27.8 | 41.6 | 28.6 | 25.1 | 25.6 | 27.8 |
| zipkin (running) | 16.1 ¹ | 59.3 | 38.7 | 14.1 ¹ | 16.1 | 21.8 |
| kafka | 39.6 | 71.8 | 40.3 | 17.8 | 25.6 | 32.0 |
| ai-inference (6 models loaded) | 52.0 | 66.1 | 42.0 | 25.1 | 27.0 | 42.0 |
| kafka-init (topics created) | 67.9 | 91.1 | 56.4 | 30.0 | 41.3 | 48.2 |
| keycloak | 97.7 | 105.9 | 77.8 | 54.4 | 65.3 | 78.3 |
| config-server | 232.6 | 241.0 | 108.5 ² | 55.7 | 69.1 | 89.8 |
| environment-alert-service | 287.5 | 274.2 | 272.9 | 82.7 | 101.8 | 136.3 |
| observation-service | 287.5 | 285.9 | 302.9 | 88.0 | 112.3 | 145.7 |
| prediction-service | 296.8 | 294.5 | 300.8 | 92.6 | 126.5 | 155.5 |
| api-gateway | 306.8 | 322.5 | 326.2 | 108.1 | 170.8 | 173.0 |
| frontend | 318.1 | 332.5 | 336.7 | 119.8 | 180.6 | 183.7 |
| **all services ready** | **318.1** | **332.5** | **336.7** | **119.8** | **180.6** | **183.7** |

¹ Readiness is only as fine as the first `ps` answer, which took 14–16 s. These services were ready at or
before that value.
² Sampling artifact: the container was briefly seen as running without health status while it restarted.
Its log shows `Started ConfigServerApplication` about 185 s after `up`.

**Before the fix.** config-server serves the configuration from the repository's `.git`, which is
bind-mounted from the Windows filesystem (19 MB, 1 799 loose objects, no pack). Reading those files through the
mount takes 20–22 s even with a warm cache. The JGit clone reads every object and packs them all, which
took about 58 s on an idle machine. During a cold start it went past the 60 s read timeout: `Read timed out
after 60,000 ms`, the context failed, Docker restarted the container (`RestartCount=1`), and the second clone
succeeded, about 2 min lost per cold start. The business services wait for config-server, Keycloak and Kafka,
then took 67–91 s each to start (log `Started … in` 67.0 s for alert-service and 91.0 s for
observation-service in run 3), because all the JVMs start at the same time on 12 vCPUs.

**After the fix** (`e8e841e`). The container entrypoint first clones the mounted repository with the git
CLI, which copies the objects once and has no read timeout. Spring Cloud Config (git backend, `search-paths:
infra/config-repo`, label `main`) then opens that clone instead of cloning on start. Its `origin` is still the
mounted repository, so new commits are fetched on the next request: a config-server started before the
commit served version `e8e841e` right after it, without a restart. In all 3 runs there was no config-server
restart and no timeout, and `Started ConfigServerApplication` took 9.3–10.2 s after the git clone.
config-server is now ready 1–12 s after Keycloak, so it is no longer on the critical path. The rest of the
start time is the business services, gateway and frontend starting under contention.

## 3. End-to-end latency: measurement → alert on the SSE stream

**Method.** [`e2e.py`](scripts/e2e.py), on the host. A listener holds `GET /api/alerts/stream` open through
the gateway (`:8080`, ADMIN token). Each run posts one batch `POST /api/observations` through the gateway
(SENSOR token, client `ecosense-simulator`) for sensor `AIRQ-01`, containing only `CO = 6.0 mg/m³` (above the
`threshold_p90` of 4.10). Each run uses a unique hourly timestamp in 2003, before the dataset, so it does not
interfere with the live replay. The latency is the time from sending the POST to receiving the SSE `alert`
event of type `THRESHOLD` whose `eventTime` equals the posted timestamp. Path measured: gateway →
observation-service (TimescaleDB commit) → Kafka `observation.ingested` → environment-alert-service (rules,
MongoDB) → SSE emitter → gateway → client. Runs are sequential with a 1 s pause.

| series | runs | alerts received | p50 | p95 | p99 | min | max | mean |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| quiet (after 15 warm-up runs) | 60 | 60 | **130.3 ms** | **305.3 ms** | 368.4 ms | 82.2 ms | 418.7 ms | 148.9 ms |
| run 1 (warm, background load) | 60 | 60 | 101.0 ms | 267.7 ms | 969.2 ms | 48.1 ms | 1622.9 ms | 143.9 ms |

The POST alone (HTTP 201 returned) took p50 63.8 ms / p95 139.3 ms (quiet) and p50 70.5 / p95 182.6 ms (run 1).
Raw files: [`raw-e2e-latency-quiet.csv`](raw-e2e-latency-quiet.csv), [`raw-e2e-latency.csv`](raw-e2e-latency.csv).

## 4. Prediction latency

**Method.** [`predlat.py`](scripts/predlat.py): sequential `POST /api/predictions` through the gateway (ADMIN
token, all horizons) for each sensor × model. There are 3 unrecorded warm-up calls per pair, then 30 recorded
calls (180 in total, all HTTP 201). *Round trip* is measured by the client. It covers the gateway,
prediction-service, the window read from observation-service, the call to ai-inference, the database write
and the Kafka publish. `latencyMs` is the value that ai-inference returns: preprocessing
(`prepare_window`), the Keras forward pass and denormalisation, without HTTP or input validation. The
simulators were running at 360× in the background. Raw file:
[`raw-prediction-latency.csv`](raw-prediction-latency.csv).

| sensor | model | n | round trip p50 | round trip p95 | `latencyMs` p50 | `latencyMs` p95 |
|---|---|---:|---:|---:|---:|---:|
| AIRQ-01 | GRU | 30 | 420.3 ms | 1011.1 ms | 162.3 ms | 357.6 ms |
| AIRQ-01 | TRANSFORMER | 30 | 239.3 ms | 352.9 ms | 43.4 ms | 71.5 ms |
| AIRQ-01 | TRANSFORMER_MT | 30 | 218.9 ms | 363.5 ms | 53.4 ms | 83.1 ms |
| JENA-01 | GRU | 30 | 209.3 ms | 686.0 ms | 90.3 ms | 342.7 ms |
| JENA-01 | TRANSFORMER | 30 | 153.2 ms | 314.7 ms | 38.3 ms | 80.5 ms |
| JENA-01 | TRANSFORMER_MT | 30 | 128.0 ms | 157.9 ms | 37.2 ms | 54.4 ms |
| **all** | | **180** | **216.8 ms** | **609.9 ms** | **55.4 ms** | **205.5 ms** |

The scheduled prediction traced in Zipkin (screenshot 08, trace `6b29b41fb4262793c199082125d8b37b`, JENA-01,
GRU) took 142.5 ms in prediction-service. That includes 2 window reads of 31.6 / 25.2 ms and the call to
ai-inference (51.8 ms). The whole trace, including alert-service consuming `prediction.created` (72.2 ms),
spans 224.7 ms across 21 spans and 4 services.

## 5. Ingestion throughput and Kafka consumer lag

**Method.** [`load.py`](scripts/load.py) is the simulator's batch builder (`tools/simulator/simulate.py`), driven
by N concurrent clients. It posts real Jena rows (6 variables per batch) through the gateway with the SENSOR
token. Timestamps are shifted −20 years (1989–1996) so that every batch is new and the live data stays
untouched. Each concurrency level runs for 30 s, and the first 3 s are dropped from the counts. The script
reads `kafka-consumer-groups --describe --all-groups` once per second (lag = log end − committed offset).
The live simulators were stopped during this test. Prometheus series of the listeners were exported
afterwards. Raw files: `raw-throughput[-quiet]-levels.csv`, `-lag.csv`, `-prometheus.csv`.

Quiet series:

| clients | batches/s accepted | measurements/s | errors | POST p50 | POST p95 | max consumer lag |
|---:|---:|---:|---:|---:|---:|---:|
| 1 | 15.9 | 95.3 | 0 | 60.9 ms | 89.9 ms | **3** |
| 2 | 25.2 | 145.7 | 0 | 75.2 ms | 114.8 ms | 480 |
| 4 | 28.4 | 170.5 | 0 | 126.2 ms | 250.3 ms | 1016 |
| 8 | 50.1 | 300.5 | 0 | 133.7 ms | 334.4 ms | 2262 |
| 16 | 80.4 | 482.5 | 0 | 176.5 ms | 389.6 ms | 3825 |

Run 1:

| clients | batches/s accepted | measurements/s | errors | POST p50 | POST p95 | max consumer lag |
|---:|---:|---:|---:|---:|---:|---:|
| 1 | 16.7 | 100.0 | 0 | 55.7 ms | 100.5 ms | **2** |
| 2 | 26.2 | 157.4 | 0 | 69.0 ms | 127.3 ms | 404 |
| 4 | 44.0 | 264.0 | 0 | 76.0 ms | 186.8 ms | 1231 |
| 8 | 74.0 | 444.2 | 0 | 93.6 ms | 214.8 ms | 2631 |
| 16 | 74.0 | 444.1 | 0 | 179.0 ms | 482.0 ms | 3945 |
| 32 | 75.1 | 450.9 | 0 | 363.3 ms | 921.3 ms | 6239 |

**Reading.**

- **Sustained** (consumer lag stays bounded): **15.9–16.7 batches/s ≈ 95–100 measurements/s** for one sensor.
- **HTTP ingestion** (observation-service + TimescaleDB, all requests 201): it accepts up to **80.4 batches/s
  (482 measurements/s)**. In run 1 it plateaued at 74–75 batches/s from 8 clients onwards. Above about
  17 batches/s the lag grows.
- The limit is consumer-side. All events of one sensor share the key `sensorId`, so they go to partition 0
  of the 3-partition topic, and each consumer group processes them on one thread:
  - environment-alert-service: about 16–19 events/s while the HTTP load runs (run 1 Prometheus), and a
    median of 25.0 events/s (max 40.7) while draining alone (quiet). Mean listener time is 50–60 ms per
    event under load.
  - prediction-service: a median of 34.8 events/s while draining alone (max 51.2).
- Backlog drain (quiet): consumer lag was back to 0 for both groups 110 s after the last level ended
  (CLI polled every 10 s). In run 1, Prometheus shows prediction-service drained about 2 min and
  alert-service about 4.3 min after the load stopped.

## 6. Resilience: ai-inference down → circuit breaker

**Configuration** (`prediction-service` application config): Retry `ai-inference` 3 attempts, 300 ms apart.
Circuit breaker `ai-inference`: COUNT_BASED window 10, minimum 5 calls, failure rate 50 %, 30 s in OPEN,
2 calls in HALF_OPEN.

**Method.** [`resilience.py`](scripts/resilience.py). Breaker state comes from `resilience4j_circuitbreaker_state`
on `prediction-service:8082/actuator/prometheus`, read after every call.

1. After 3 baseline calls, run `docker compose stop ai-inference`.
2. Call `POST /api/predictions` (JENA-01, GRU) through the gateway every 1 s until the state is `open`.
3. Send 3 probe calls while OPEN.
4. Run `docker compose start ai-inference`, then call every 2 s until the state is `closed`.

Times are measured from the moment the stop/start command returned. Raw files:
[`raw-resilience-quiet.csv`](raw-resilience-quiet.csv), [`raw-resilience.csv`](raw-resilience.csv).

| | quiet | run 1 |
|---|---:|---:|
| `docker compose stop ai-inference` duration | 1.3 s | 1.6 s |
| time until breaker OPEN | **12.7 s** | **12.6 s** |
| client requests needed (each retried 3×) | 2 | 2 |
| duration of those 2 failing requests | 6.79 s, 4.71 s | 6.73 s, 4.68 s |
| response while ai-inference down | HTTP 503 `ErrorResponse`, `error` "Service Unavailable", `message` "Prévision indisponible" | same |
| response time while OPEN (fail fast, 3 probes) | 84.4 / 70.1 / 67.8 ms | 41.3 / 68.5 / 71.1 ms |
| ai-inference `healthy` after `start` | 8.8 s | 13.9 s |
| first HTTP 201 after `start` | 27.1 s | 27.5 s |
| breaker CLOSED after `start` | **27.3 s** | **27.8 s** |

The breaker stays OPEN for 30 s from the moment it opened, even after ai-inference is healthy again. It
opened at about 12.7 s after the stop, and the start was issued about 16.5 s after the stop. So
OPEN + 30 s falls about 26 s after the start. The first call after that is let through (HALF_OPEN), succeeds,
and the breaker closes.

## 7. Recovery: environment-alert-service killed under load

**Method.** [`recovery.py`](scripts/recovery.py), two parts. Raw files:
[`raw-recovery-quiet.json`](raw-recovery-quiet.json), [`raw-recovery.json`](raw-recovery.json).

- **A. Crash during load.**
  1. `load.py` posts at a sustainable rate (1 client, 120 s).
  2. At t = 30 s, `docker kill` (SIGKILL) the alert-service container.
  3. The container stayed `exited`: the `unless-stopped` policy did not restart it. After 5 s the script
     runs `docker compose start`.
  4. The script then records the time to `healthy` and the lag of group `alert-service` on
     `observation.ingested`, and reads `ecosense_kafka_duplicates_total` after recovery (the counter
     restarts at 0 with the JVM).
  5. It checks MongoDB: number of `processed_events`, number of alerts, and alerts duplicated on
     (sensorId, variableCode, type, source, eventTime).
- **B. Forced replay.**
  1. Stop alert-service gracefully.
  2. Rewind its committed offset on `observation.ingested:0` by 500
     (`kafka-consumer-groups --reset-offsets --shift-by -500`).
  3. Start it again. All 500 events must be skipped as duplicates, with no new alert and no new
     `processed_events`.

| A. crash during load | quiet | run 1 |
|---|---:|---:|
| load during the test (1 client) | 12.9 batches/s, 0 errors | 17.1 batches/s, 0 errors |
| committed / end offset at kill | 19 517 / 19 522 | 11 228 / 11 238 |
| manual `start` issued after kill | 5.5 s | 5.1 s |
| container `healthy` after kill | **58.1 s** | **43.1 s** |
| peak consumer lag | 1016 | 1462 |
| lag back to 0 after kill (load ended at about 90 s) | **112.2 s** | **126.8 s** |
| events consumed during test A (committed-offset delta) | 1 586 | 2 064 (+1 `prediction.created`) |
| new `processed_events` documents during test A | 1 586 | 2 065 |
| duplicates skipped (`ecosense_kafka_duplicates_total`) | 0 | 0 |
| duplicated alerts in MongoDB | 0 | 0 |

No event was lost or processed twice: the new `processed_events` equal the consumed offsets.

| B. forced replay of 500 events | quiet | run 1 |
|---|---:|---:|
| container `healthy` after `start` | 31.0 s | 38.9 s |
| lag 500 → 0 after `start` | 38.9 s | 47.2 s |
| duplicates skipped | **500** | **500** |
| alerts before → after | 1712 → 1712 | 916 → 916 |
| `processed_events` before → after | 20 794 → 20 794 | 13 003 → 13 003 |

## 8. Memory per container at steady state

**Method.** About 50 min after the first cold start (the other project's pytest job may still have
been running), after the load tests of run 1, with both simulators at
360× (one hourly batch every 10 s per sensor), a GRU schedule every 5 min, and no client otherwise.
`docker stats --no-stream` was run 3 times, 60 s apart (2026-12-22 00:06:32, 00:07:34 and 00:08:37 UTC).
Raw file: [`raw-docker-stats.txt`](raw-docker-stats.txt).

| container | mean MiB | range MiB | limit MiB |
|---|---:|---:|---:|
| keycloak | 814 | 813–814 | 1280 |
| kafka | 624 | 603–665 | 1024 |
| prediction-service | 581 | 581–582 | 768 |
| observation-service | 514 | 513–514 | 768 |
| environment-alert-service | 378 | 376–381 | 768 |
| api-gateway | 356 | 356–356 | 640 |
| zipkin | 347 | 346–348 | 512 |
| config-server | 325 | 324–326 | 512 |
| ai-inference (6 models) | 283 | 282–283 | 1536 |
| postgres-observation (TimescaleDB) | 201 | 196–210 | 512 |
| mongo | 200 | 97–253 | 512 |
| grafana | 83 | 82–84 | 256 |
| prometheus | 70 | 69–73 | 384 |
| consul | 44 | 43–44 | 192 |
| postgres-prediction | 43 | 43–43 | 256 |
| frontend (nginx) | 11 | 11–12 | 64 |
| **total (16 containers)** | **4 874** | | 9 984 |

CPU is idle between short periodic bursts: alert-service, MongoDB and Kafka rise to 85–190 % for a few
seconds, and everything else stays under 5 % (same file, and repeated samples taken at 5 s intervals).

## 9. Code size, tests, contracts

**Lines of code.** [`loc.py`](scripts/loc.py) counts non-blank lines that are not comments, excluding
`node_modules`, `dist`, `target` and the two notebook-generated modules (`ecosense_preprocessing.py`, 63
lines; `ecosense_layers.py`, 46 lines). Config = YAML/SQL in the service, CSS for the frontend.

| unit | language | main | test | config / SQL / CSS |
|---|---|---:|---:|---:|
| observation-service | Java | 2 045 | 1 051 | 126 |
| prediction-service | Java | 1 818 | 1 067 | 137 |
| environment-alert-service | Java | 2 062 | 1 280 | 43 (+21 test) |
| api-gateway | Java | 707 | 427 | 12 |
| config-server | Java | 11 | 61 | 31 |
| ai-inference | Python | 347 | 155 | – |
| frontend | TypeScript (ts + tsx) | 9 649 | 1 037 | 3 761 |
| simulator | Python | 243 | 83 | – |
| **total** | | **16 882** | **5 161** | **4 110** (+21 test) |

**Tests.**

| unit | framework | tests | source |
|---|---|---:|---|
| observation-service | JUnit 5 + RestAssured + Testcontainers | 49 | last Surefire/Failsafe reports, equal to the `@Test` count at `307d1de` |
| prediction-service | same | 28 | same |
| environment-alert-service | same | 40 | same |
| api-gateway | JUnit 5 | 14 | same |
| config-server | JUnit 5 | 2 | same |
| ai-inference | pytest (in its image) | 26 | `pytest --collect-only`: 21 functions, some parametrized |
| frontend | Vitest | 105 | `vitest run`: 16 files, 105 passed |
| simulator | unittest | 7 | `python -m unittest`: 7 passed |
| **total** | | **271** | |

**Contracts** (v1.1.0):

| file | spec | paths | operations |
|---|---|---:|---:|
| `api/observation-service.openapi.yaml` | OpenAPI 3.0.3 | 10 | 12 |
| `api/environment-alert-service.openapi.yaml` | OpenAPI 3.0.3 | 9 | 10 |
| `api/prediction-service.openapi.yaml` | OpenAPI 3.0.3 | 6 | 8 |
| `api/ai-inference.openapi.yaml` | OpenAPI 3.0.3 | 5 | 5 |
| `api/api-gateway.openapi.yaml` | OpenAPI 3.0.3 | 2 | 2 |
| **REST total** | | **32** | **37** |
| `events/asyncapi.yaml` | AsyncAPI 2.6.0 | 3 channels | 3 (`observation.ingested`, `prediction.created`, `alert.raised`) |

## 10. Versions (read from the running containers / built artifacts)

| component | version |
|---|---|
| Java | OpenJDK 21.0.13.1 (eclipse-temurin 21 JRE), `java.version` 21 |
| Spring Boot | 4.1.3 |
| Spring Cloud | 2025.1.5 (Gateway server-webflux 5.0.5, OpenFeign 5.0.4) |
| Spring Kafka / kafka-clients | 4.1.3 / 4.2.2 |
| Resilience4j / MapStruct / Micrometer Tracing | 2.3.0 / 1.6.3 / 1.7.3 |
| Python | 3.12.16 |
| TensorFlow / Keras | 2.21.0 / 3.15.1 |
| NumPy / FastAPI | 2.5.5 / 0.168.4 |
| React / TypeScript / Vite / Vitest | 19.3.1 / 5.9.3 / 8.4.4 / 5.1.2 (build image node:24-alpine, served by nginx 1.27) |
| Kafka | Confluent `cp-kafka` 7.9.0 (`7.9.0-ccs`), KRaft mode (broker + controller) |
| Keycloak | 26.4.7 |
| PostgreSQL / TimescaleDB | 16.6 / 2.17.2 (observation), postgres:16-alpine (prediction) |
| MongoDB | 7.0.50 (`mongod --version`) |
| Consul / Prometheus / Grafana / Zipkin | 1.20.6 / 3.5.0 / 11.6.0 / 3.5.1 |

## 11. Screenshots (1440 × 900, PNG)

Captured with [`shots.py`](scripts/shots.py) (headless Edge, viewport 1440 × 900, device scale 1, UI as
shipped), logged in as `admin` while the simulators replayed at 360×.

| file | content |
|---|---|
| `01-carte-station.png` | Carte, station AIRQ-01 selected (live CO, +6 h risk, 90 % interval, +1/+6/+24 h) |
| `02-previsions.png` | Prévisions, AIRQ-01, GRU, 48 h history + forecast with interval and P90 threshold |
| `03-alertes-detail.png` | Alertes, a live OPEN THRESHOLD alert (CO 5.80 > 4.10 mg/m³, replay 25/02/2005 09:00) with its detail open |
| `04-modeles.png` | Modèles, GRU vs Transformer vs multi-task (air quality) |
| `05-plateforme.png` | Plateforme, live architecture + path of the scheduled prediction trace |
| `06-capteurs.png` | Capteurs, AIRQ-01, 7 days, data quality |
| `07-grafana-dashboard.png` | Grafana "EcoSense" dashboard, last hour (includes the load and outage tests) |
| `08-zipkin-trace-scheduled-prediction.png` | Zipkin, trace `6b29b41f…b37b` of `ecosense.prediction.scheduled` (21 spans, 4 services) |

For screenshot 03, the air-quality simulator was paused the moment the alert opened, so that it stayed
OPEN for the capture (the next hourly value resolves it).
