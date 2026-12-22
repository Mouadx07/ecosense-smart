import logging
from contextlib import asynccontextmanager

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from prometheus_fastapi_instrumentator import Instrumentator
from starlette.exceptions import HTTPException as StarletteHTTPException

from app.core import consul
from app.core.settings import get_settings
from app.errors import error_response
from app.inference import InvalidInputError
from app.registry import ModelNotFoundError, ModelRegistry
from app.routers import health, models, predict

logging.basicConfig(level=logging.INFO)


@asynccontextmanager
async def lifespan(app: FastAPI):
    settings = get_settings()
    registry = ModelRegistry()
    registry.load_all(settings.models_dir, warm_up=settings.warm_up)
    app.state.registry = registry
    consul.register(settings)
    try:
        yield
    finally:
        consul.deregister(settings)


app = FastAPI(title="EcoSense ai-inference", version="1.1.0", lifespan=lifespan)
app.include_router(health.router)
app.include_router(models.router)
app.include_router(predict.router)
Instrumentator().instrument(app).expose(app, include_in_schema=False)


@app.exception_handler(ModelNotFoundError)
async def model_not_found(request: Request, exc: ModelNotFoundError):
    return error_response(request, 404, exc.args[0])


@app.exception_handler(InvalidInputError)
async def invalid_input(request: Request, exc: InvalidInputError):
    return error_response(request, 422, str(exc))


@app.exception_handler(StarletteHTTPException)
async def http_error(request: Request, exc: StarletteHTTPException):
    return error_response(request, exc.status_code, str(exc.detail))


@app.exception_handler(RequestValidationError)
async def validation_error(request: Request, exc: RequestValidationError):
    return error_response(request, 422, "; ".join(e["msg"] for e in exc.errors()))
