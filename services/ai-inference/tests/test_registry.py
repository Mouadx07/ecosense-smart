import os

from app.registry import ModelNotFoundError, ModelRegistry

import pytest


@pytest.fixture(scope="module")
def registry():
    r = ModelRegistry()
    r.load_all(os.environ["MODELS_DIR"], warm_up=False)
    return r


def test_loads_six_models(registry):
    assert len(registry) == 6
    keys = {(m.dataset, m.model_type) for m in registry.list()}
    assert keys == {
        (d, t)
        for d in ("uci_air_quality", "jena_climate")
        for t in ("gru", "transformer", "transformer_mt")
    }


def test_metadata_mapping(registry):
    loaded = registry.get("jena_climate", "gru")
    meta, raw = loaded.metadata, loaded.raw_metadata
    assert meta.variables == raw["features"]
    assert meta.window_size == raw["window"]
    assert meta.threshold_p90 == raw["alert"]["threshold_p90"]
    assert meta.residual_sigma_1h == raw["outlier"]["sigma_residual_1h_validation"]
    assert set(meta.conformal_q) == {"1", "6", "24"}
    assert "param_count" in meta.test_metrics


def test_unknown_model(registry):
    with pytest.raises(ModelNotFoundError):
        registry.get("jena_climate", "lstm")
