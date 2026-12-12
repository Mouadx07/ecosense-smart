from datetime import datetime
from typing import Any, Literal

from pydantic import BaseModel


class ModelMetadata(BaseModel):
    dataset: str
    model_type: str
    version: str
    variables: list[str]
    window_size: int
    horizons: list[int]
    mean: list[float]
    std: list[float]
    trained_at: datetime
    target: str
    input_rows_required: int
    ffill_limit: int | None = None
    threshold_p90: float
    tau_regression: float
    tau_probability: float | None = None
    residual_sigma_1h: float
    conformal_q: dict[str, float]
    test_metrics: dict[str, Any] = {}

    @classmethod
    def from_bundle(cls, meta: dict[str, Any]) -> "ModelMetadata":
        alert = meta["alert"]
        test_metrics = dict(meta.get("metrics", {}))
        for key in ("param_count", "selected_seed", "trained_at"):
            if key in meta:
                test_metrics[key] = meta[key]
        return cls(
            dataset=meta["dataset"],
            model_type=meta["model_type"],
            version=meta["version"],
            variables=meta["features"],
            window_size=meta["window"],
            horizons=meta["horizons"],
            mean=meta["mean"],
            std=meta["std"],
            trained_at=meta["trained_at"],
            target=meta["target"],
            input_rows_required=meta["input_rows_required"],
            ffill_limit=meta.get("ffill_limit"),
            threshold_p90=alert["threshold_p90"],
            tau_regression=alert["tau_regression"],
            tau_probability=alert.get("tau_probability"),
            residual_sigma_1h=meta["outlier"]["sigma_residual_1h_validation"],
            conformal_q=meta["conformal"]["q_target_by_horizon"],
            test_metrics=test_metrics,
        )


class HealthResponse(BaseModel):
    status: Literal["UP", "DOWN"]
    models_loaded: int


class ErrorResponse(BaseModel):
    timestamp: datetime
    status: int
    error: str
    message: str
    path: str
    traceId: str | None = None


class PredictRequest(BaseModel):
    dataset: str
    model_type: str
    rows: list[list[float | None]]
    timestamps: list[datetime]


class IntervalDto(BaseModel):
    horizon: int
    variable: str
    lower: float
    upper: float
    coverage: float


class PredictResponse(BaseModel):
    dataset: str
    model_type: str
    model_version: str
    horizons: list[int]
    variables: list[str]
    values: list[list[float]]
    intervals: list[IntervalDto]
    exceedance_probability: float | None = None
    latency_ms: float
