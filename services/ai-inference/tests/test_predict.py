import json
import os
from pathlib import Path

import pytest

MODELS_DIR = Path(os.environ["MODELS_DIR"])
PARITY_FILES = sorted(MODELS_DIR.glob("*/*/parity_sample.json"))


def load(path: Path) -> dict:
    return json.loads(path.read_text(encoding="utf-8"))


def request_body(sample: dict) -> dict:
    return {k: sample[k] for k in ("dataset", "model_type", "rows", "timestamps")}


@pytest.fixture(scope="module")
def sample():
    return load(MODELS_DIR / "uci_air_quality" / "gru" / "parity_sample.json")


def test_all_parity_samples_present():
    assert len(PARITY_FILES) == 6


@pytest.mark.parametrize("path", PARITY_FILES, ids=lambda p: f"{p.parent.parent.name}/{p.parent.name}")
def test_parity(client, path):
    sample = load(path)
    r = client.post("/predict", json=request_body(sample))
    assert r.status_code == 200, r.text
    body = r.json()
    tol = sample["tolerance"]
    expected = sample["expected_values"]
    assert len(body["values"]) == len(expected) == 3
    for got_row, exp_row in zip(body["values"], expected):
        assert got_row == pytest.approx(exp_row, abs=tol)
    assert body["exceedance_probability"] == pytest.approx(sample["expected_probability"], abs=tol)
    assert body["horizons"] == [1, 6, 24]
    assert body["latency_ms"] > 0


def test_intervals(client, sample):
    meta = load(MODELS_DIR / "uci_air_quality" / "gru" / "metadata.json")
    body = client.post("/predict", json=request_body(sample)).json()
    target_idx = meta["features"].index(meta["target"])
    assert [i["horizon"] for i in body["intervals"]] == meta["horizons"]
    for k, interval in enumerate(body["intervals"]):
        value = body["values"][k][target_idx]
        q = meta["conformal"]["q_target_by_horizon"][str(interval["horizon"])]
        assert interval["variable"] == meta["target"]
        assert interval["coverage"] == 0.9
        assert interval["upper"] == pytest.approx(value + q)
        assert interval["lower"] == pytest.approx(max(value - q, 0.0))
    assert body["model_version"] == meta["version"]
    assert body["variables"] == meta["features"]


def assert_error(r, status, path="/predict"):
    assert r.status_code == status, r.text
    body = r.json()
    assert body["status"] == status
    assert body["path"] == path
    assert body["message"]


def test_wrong_row_count(client, sample):
    body = request_body(sample)
    body["rows"] = body["rows"][1:]
    body["timestamps"] = body["timestamps"][1:]
    assert_error(client.post("/predict", json=body), 422)


def test_wrong_value_count(client, sample):
    body = request_body(sample)
    body["rows"] = [row[:-1] for row in body["rows"]]
    assert_error(client.post("/predict", json=body), 422)


def test_timestamp_count_mismatch(client, sample):
    body = request_body(sample)
    body["timestamps"] = body["timestamps"][:-1]
    assert_error(client.post("/predict", json=body), 422)


def test_non_hourly_timestamps(client, sample):
    body = request_body(sample)
    body["timestamps"][5] = body["timestamps"][5].replace(":00:00", ":30:00")
    assert_error(client.post("/predict", json=body), 422)


def test_last_row_empty(client, sample):
    body = request_body(sample)
    body["rows"][-1] = [None] * len(body["rows"][-1])
    assert_error(client.post("/predict", json=body), 422)


def test_too_many_nulls(client, sample):
    body = request_body(sample)
    body["rows"] = [[None] * len(row) for row in body["rows"][:-1]] + [body["rows"][-1]]
    assert_error(client.post("/predict", json=body), 422)


def test_invalid_body(client):
    assert_error(client.post("/predict", json={"dataset": "uci_air_quality"}), 422)


def test_unknown_model(client, sample):
    body = request_body(sample)
    body["model_type"] = "lstm"
    assert_error(client.post("/predict", json=body), 404)


def test_unknown_dataset(client, sample):
    body = request_body(sample)
    body["dataset"] = "beijing"
    assert_error(client.post("/predict", json=body), 404)


def test_latency_metric(client, sample):
    client.post("/predict", json=request_body(sample))
    metrics = client.get("/metrics").text
    assert 'ecosense_inference_latency_seconds_count{dataset="uci_air_quality",model="gru"}' in metrics
