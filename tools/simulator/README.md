# Simulateur de capteurs

Rejoue un jeu de données de `data/` (une ligne par heure) et envoie un lot de mesures par heure simulée
à `POST /api/observations` via la Gateway. Python 3.12, bibliothèque standard uniquement.

```bash
python tools/download_data.py
export SIM_CLIENT_SECRET=simulator-dev-secret   # client ecosense-simulator (rôle SENSOR), voir .env

# 10 heures de Jena, sans pause
python tools/simulator/simulate.py --dataset jena --speed 0 --start-row 1000 --rows 10

# Air Quality à 60x (une heure par minute), anomalie de 5 sigma sur CO à la ligne 32 (alerte OUTLIER)
python tools/simulator/simulate.py --dataset airq --start-row 8000 --rows 40 --inject-anomaly --anomaly-sigma 5 --anomaly-row 32

# Démo : dépassement de CO en moins d'une minute (pic de 5 sigma après la première prévision)
python tools/simulator/simulate.py --scenario co-breach --speed 360

# Démo : montée réelle de CO (mars 2005), EARLY_WARNING environ 6 h avant THRESHOLD
python tools/simulator/simulate.py --scenario co-episode --speed 360
```

Options : `--gateway` (défaut `http://localhost:8080` ou `SIM_GATEWAY`), `--data-dir`, `--models-dir`.
Le jeton est obtenu auprès de Keycloak (client credentials) et renouvelé avant expiration :
`--keycloak` (défaut `http://localhost:8180` ou `SIM_KEYCLOAK`), `--client-id`, `--client-secret`.
`SIM_TOKEN` permet de forcer un jeton fixe.
Avec `--scenario`, l'historique nécessaire à la première prévision est envoyé sans pause ; les scénarios
se rejouent dans l'ordre `co-breach` puis `co-episode`, car les prévisions partent des lignes les plus récentes.
Le sigma résiduel et l'ordre des variables viennent de `models/<dataset>/gru/metadata.json`.

Tests : `cd tools/simulator && python -m unittest -q`
