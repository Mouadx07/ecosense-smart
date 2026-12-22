import asyncio

import pytest
from fastapi import FastAPI

from app import main


def test_service_is_deregistered_when_the_application_stops_on_an_error(monkeypatch):
    calls = []
    monkeypatch.setattr(main.ModelRegistry, "load_all", lambda *args, **kwargs: None)
    monkeypatch.setattr(main.consul, "register", lambda settings: calls.append("register"))
    monkeypatch.setattr(main.consul, "deregister", lambda settings: calls.append("deregister"))

    async def run():
        async with main.lifespan(FastAPI()):
            raise RuntimeError("stopped")

    with pytest.raises(RuntimeError, match="stopped"):
        asyncio.run(run())
    assert calls == ["register", "deregister"]
