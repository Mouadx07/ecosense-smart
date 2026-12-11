# ai-inference

Service FastAPI (Python 3.12, TensorFlow 2.21, CPU) qui charge au démarrage les six modèles de
`models/` et expose leurs métadonnées. Il n'est accessible que sur le réseau Docker (port 8000).

| Endpoint | Rôle |
|---|---|
| `GET /health` | `{"status":"UP","models_loaded":6}` (check Consul) |
| `GET /models` | Métadonnées des modèles chargés |
| `GET /models/{dataset}/{model_type}` | Métadonnées d'un modèle |
| `GET /metrics` | Métriques Prometheus |

Le dossier `app/ml/` est produit par le notebook : ne pas le modifier à la main.

## Lancer

```bash
docker compose --profile core up -d ai-inference
```

Variables : `MODELS_DIR` (défaut `/models`), `SERVICE_HOST`, `SERVICE_PORT`, `CONSUL_HOST`, `CONSUL_PORT`.

## Tester

Les tests tournent dans l'image, sans installer TensorFlow sur le poste :

```bash
docker compose run --rm ai-inference pytest -q
```
