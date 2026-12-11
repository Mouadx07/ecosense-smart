import os
from pathlib import Path

import pytest
from fastapi.testclient import TestClient

if "MODELS_DIR" not in os.environ:
    os.environ["MODELS_DIR"] = str(Path(__file__).resolve().parents[3] / "models")
os.environ.pop("CONSUL_HOST", None)


@pytest.fixture(scope="session")
def client():
    from app.main import app

    with TestClient(app) as c:
        yield c
