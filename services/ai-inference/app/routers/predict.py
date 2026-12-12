from fastapi import APIRouter, Request

from app import inference
from app.schemas import ErrorResponse, PredictRequest, PredictResponse

router = APIRouter(tags=["ai-inference"])


@router.post(
    "/predict",
    response_model=PredictResponse,
    responses={404: {"model": ErrorResponse}, 422: {"model": ErrorResponse}},
)
def predict(body: PredictRequest, request: Request):
    loaded = request.app.state.registry.get(body.dataset, body.model_type)
    return inference.predict(body, loaded)
