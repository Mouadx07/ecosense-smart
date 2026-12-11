import logging

import httpx

from app.core.settings import Settings

log = logging.getLogger(__name__)


def _service_id(settings: Settings) -> str:
    return f"{settings.service_name}-{settings.service_host}-{settings.service_port}"


def _base_url(settings: Settings) -> str:
    return f"http://{settings.consul_host}:{settings.consul_port}/v1/agent/service"


def register(settings: Settings) -> None:
    if not settings.consul_host:
        return
    payload = {
        "ID": _service_id(settings),
        "Name": settings.service_name,
        "Address": settings.service_host,
        "Port": settings.service_port,
        "Tags": ["python", "fastapi"],
        "Meta": {"metrics_path": "/metrics"},
        "Check": {
            "HTTP": f"http://{settings.service_host}:{settings.service_port}/health",
            "Interval": "10s",
            "Timeout": "5s",
            "DeregisterCriticalServiceAfter": "1m",
        },
    }
    try:
        httpx.put(f"{_base_url(settings)}/register", json=payload, timeout=5).raise_for_status()
        log.info("Registered %s in Consul", payload["ID"])
    except httpx.HTTPError as exc:
        log.warning("Consul registration failed: %s", exc)


def deregister(settings: Settings) -> None:
    if not settings.consul_host:
        return
    try:
        httpx.put(f"{_base_url(settings)}/deregister/{_service_id(settings)}", timeout=5)
    except httpx.HTTPError as exc:
        log.warning("Consul deregistration failed: %s", exc)
