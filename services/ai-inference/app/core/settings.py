from functools import lru_cache

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", extra="ignore")

    models_dir: str = "/models"
    service_name: str = "ai-inference"
    service_host: str = "ai-inference"
    service_port: int = 8000
    consul_host: str | None = None
    consul_port: int = 8500
    warm_up: bool = True


@lru_cache
def get_settings() -> Settings:
    return Settings()
