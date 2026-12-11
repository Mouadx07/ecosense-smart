from fastapi import APIRouter, Request

from app.schemas import ErrorResponse, ModelMetadata

router = APIRouter(prefix="/models", tags=["ai-inference"])


@router.get("", response_model=list[ModelMetadata])
def list_models(request: Request):
    return request.app.state.registry.list()


@router.get(
    "/{dataset}/{model_type}",
    response_model=ModelMetadata,
    responses={404: {"model": ErrorResponse}},
)
def get_model(dataset: str, model_type: str, request: Request):
    return request.app.state.registry.get(dataset, model_type).metadata
