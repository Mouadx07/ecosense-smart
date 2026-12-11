from fastapi import APIRouter, Request

from app.errors import error_response
from app.schemas import ErrorResponse, HealthResponse

router = APIRouter(tags=["ai-inference"])


@router.get("/health", response_model=HealthResponse, responses={503: {"model": ErrorResponse}})
def health(request: Request):
    loaded = len(request.app.state.registry)
    if loaded == 0:
        return error_response(request, 503, "No model loaded")
    return HealthResponse(status="UP", models_loaded=loaded)
