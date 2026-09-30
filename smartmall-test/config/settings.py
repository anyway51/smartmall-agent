from dataclasses import dataclass
from functools import lru_cache
import os
from pathlib import Path

from dotenv import load_dotenv


PROJECT_ROOT = Path(__file__).resolve().parents[1]
load_dotenv(PROJECT_ROOT / ".env")


@dataclass(frozen=True)
class Settings:
    base_url: str
    http_timeout: float
    db_host: str
    db_port: int
    db_name: str
    db_username: str
    db_password: str


@lru_cache
def get_settings() -> Settings:
    return Settings(
        base_url=os.getenv("SMARTMALL_BASE_URL", "http://localhost:8080").rstrip("/"),
        http_timeout=float(os.getenv("SMARTMALL_HTTP_TIMEOUT", "5")),
        db_host=os.getenv("SMARTMALL_TEST_DB_HOST", "127.0.0.1"),
        db_port=int(os.getenv("SMARTMALL_TEST_DB_PORT", "3307")),
        db_name=os.getenv("SMARTMALL_TEST_DB_NAME", "smartmall"),
        db_username=os.getenv("SMARTMALL_TEST_DB_USERNAME", "smartmall"),
        db_password=os.getenv("SMARTMALL_TEST_DB_PASSWORD", ""),
    )
