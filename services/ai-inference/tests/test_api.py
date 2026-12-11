def test_health(client):
    r = client.get("/health")
    assert r.status_code == 200
    assert r.json() == {"status": "UP", "models_loaded": 6}


def test_list_models(client):
    r = client.get("/models")
    assert r.status_code == 200
    items = r.json()
    assert len(items) == 6
    for m in items:
        assert m["threshold_p90"] > 0
        assert set(m["conformal_q"]) == {"1", "6", "24"}
        assert m["input_rows_required"] >= m["window_size"]


def test_get_model(client):
    r = client.get("/models/uci_air_quality/transformer_mt")
    assert r.status_code == 200
    assert r.json()["model_type"] == "transformer_mt"


def test_get_model_not_found(client):
    r = client.get("/models/uci_air_quality/lstm")
    assert r.status_code == 404
    body = r.json()
    assert set(body) == {"timestamp", "status", "error", "message", "path", "traceId"}
    assert body["status"] == 404
    assert body["path"] == "/models/uci_air_quality/lstm"
    assert body["traceId"] is None


def test_metrics(client):
    assert client.get("/metrics").status_code == 200
