# Modèles de prévision

Six modèles entraînés par le notebook `notebooks/EcoSense_GRU_vs_Transformer_V3_1.ipynb` (version 3.1.1) :

```
models/uci_air_quality/{gru,transformer,transformer_mt}/
models/jena_climate/{gru,transformer,transformer_mt}/
```

Chaque dossier contient :

| Fichier | Contenu |
|---|---|
| `model.keras` | Modèle Keras 3 (TensorFlow 2.21), à charger avec `compile=False` |
| `metadata.json` | Variables et leur ordre, fenêtre, normalisation, seuils d'alerte, calibration de la probabilité, intervalles conformes, métriques de test |
| `parity_sample.json` | Une entrée réelle et la sortie attendue : test de non-régression du service `ai-inference` |

Le prétraitement et la couche d'ancrage partagés avec l'entraînement se trouvent dans
`services/ai-inference/app/ml/`. Ces fichiers et les `metadata.json` sont produits par le notebook :
pour mettre à jour un modèle, relancer le notebook plutôt que de les modifier à la main.
