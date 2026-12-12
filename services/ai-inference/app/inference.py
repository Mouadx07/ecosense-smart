import time
from datetime import timedelta
from typing import Any

import numpy as np
import pandas as pd
from prometheus_client import Histogram

from app.ml.ecosense_preprocessing import denormalize, exceedance_probability, prepare_window
from app.registry import LoadedModel
from app.schemas import IntervalDto, PredictRequest, PredictResponse

COVERAGE = 0.9
MAX_MISSING_RATIO = 0.3

INFERENCE_LATENCY = Histogram(
    "ecosense_inference_latency_seconds",
    "Preprocessing and model inference time",
    ["dataset", "model"],
    buckets=(0.005, 0.01, 0.025, 0.05, 0.1, 0.25, 0.5, 1.0, 2.5, 5.0),
)


class InvalidInputError(ValueError):
    pass


def validate(req: PredictRequest, meta: dict[str, Any]) -> None:
    expected_rows = meta["input_rows_required"]
    n_features = len(meta["features"])
    if len(req.rows) != expected_rows:
        raise InvalidInputError(f"Expected {expected_rows} rows, got {len(req.rows)}")
    for i, row in enumerate(req.rows):
        if len(row) != n_features:
            raise InvalidInputError(f"Row {i} has {len(row)} values, expected {n_features}")
    if len(req.timestamps) != len(req.rows):
        raise InvalidInputError(f"Expected {len(req.rows)} timestamps, got {len(req.timestamps)}")
    one_hour = timedelta(hours=1)
    for i in range(1, len(req.timestamps)):
        if req.timestamps[i] - req.timestamps[i - 1] != one_hour:
            raise InvalidInputError(f"Timestamps must be strictly hourly (break at index {i})")
    if all(v is None for v in req.rows[-1]):
        raise InvalidInputError("The most recent row has no value")
    missing = sum(v is None for row in req.rows for v in row)
    total = expected_rows * n_features
    if missing > MAX_MISSING_RATIO * total:
        raise InvalidInputError(f"Too many missing values: {missing}/{total} (max {MAX_MISSING_RATIO:.0%})")


def predict(req: PredictRequest, loaded: LoadedModel) -> PredictResponse:
    meta = loaded.raw_metadata
    validate(req, meta)

    raw = np.array([[np.nan if v is None else v for v in row] for row in req.rows], dtype="float64")
    timestamps = pd.DatetimeIndex(req.timestamps)

    start = time.perf_counter()
    x = prepare_window(raw, timestamps, meta)
    out = loaded.keras_model(x, training=False)
    if isinstance(out, dict):
        out = out["reg"]
    values = denormalize(np.asarray(out)[0], meta)
    elapsed = time.perf_counter() - start
    INFERENCE_LATENCY.labels(dataset=req.dataset, model=req.model_type).observe(elapsed)

    target = meta["target"]
    target_idx = meta["features"].index(target)
    clip_lower = target in meta.get("nonnegative", [])
    q_by_horizon = meta["conformal"]["q_target_by_horizon"]
    intervals = []
    for i, h in enumerate(meta["horizons"]):
        value = float(values[i, target_idx])
        q = float(q_by_horizon[str(h)])
        lower = value - q
        intervals.append(
            IntervalDto(
                horizon=h,
                variable=target,
                lower=max(lower, 0.0) if clip_lower else lower,
                upper=value + q,
                coverage=COVERAGE,
            )
        )

    return PredictResponse(
        dataset=req.dataset,
        model_type=req.model_type,
        model_version=meta["version"],
        horizons=meta["horizons"],
        variables=meta["features"],
        values=values.tolist(),
        intervals=intervals,
        exceedance_probability=exceedance_probability(values, meta),
        latency_ms=elapsed * 1000.0,
    )
