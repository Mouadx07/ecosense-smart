import json
import logging
from dataclasses import dataclass
from pathlib import Path
from typing import Any

import keras
import numpy as np

import app.ml.ecosense_layers  # noqa: F401  registers custom layers before load_model
from app.schemas import ModelMetadata

log = logging.getLogger(__name__)


@dataclass(frozen=True)
class LoadedModel:
    key: str
    keras_model: keras.Model
    metadata: ModelMetadata
    raw_metadata: dict[str, Any]


class ModelNotFoundError(KeyError):
    pass


class ModelRegistry:
    def __init__(self) -> None:
        self._models: dict[str, LoadedModel] = {}

    @staticmethod
    def key(dataset: str, model_type: str) -> str:
        return f"{dataset}/{model_type}"

    def load_all(self, path: str, warm_up: bool = True) -> None:
        for meta_file in sorted(Path(path).glob("*/*/metadata.json")):
            raw = json.loads(meta_file.read_text(encoding="utf-8"))
            metadata = ModelMetadata.from_bundle(raw)
            model = keras.models.load_model(meta_file.parent / "model.keras", compile=False)
            if warm_up:
                self._warm_up(model)
            key = self.key(metadata.dataset, metadata.model_type)
            self._models[key] = LoadedModel(key, model, metadata, raw)
            log.info("Loaded model %s (v%s)", key, metadata.version)

    @staticmethod
    def _warm_up(model: keras.Model) -> None:
        inputs = [np.zeros((1, *t.shape[1:]), dtype="float32") for t in model.inputs]
        model.predict(inputs if len(inputs) > 1 else inputs[0], verbose=0)

    def get(self, dataset: str, model_type: str) -> LoadedModel:
        try:
            return self._models[self.key(dataset, model_type)]
        except KeyError:
            raise ModelNotFoundError(f"Model {dataset}/{model_type} not found") from None

    def list(self) -> list[ModelMetadata]:
        return [m.metadata for m in self._models.values()]

    def __len__(self) -> int:
        return len(self._models)
