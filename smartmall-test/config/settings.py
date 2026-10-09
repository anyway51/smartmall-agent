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
    redis_host: str
    redis_port: int
    redis_password: str
    redis_db: int
    product_cache_key_prefix: str
    product_cache_ttl_seconds: int
    product_cache_ttl_jitter_seconds: int
    product_cache_null_ttl_seconds: int
    order_idempotency_key_prefix: str
    rabbitmq_host: str
    rabbitmq_port: int
    rabbitmq_management_port: int
    rabbitmq_username: str
    rabbitmq_password: str
    rabbitmq_vhost: str
    rabbitmq_payment_exchange: str
    rabbitmq_payment_routing_key: str
    rabbitmq_payment_queue: str
    rabbitmq_payment_dlq: str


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
        redis_host=os.getenv("SMARTMALL_TEST_REDIS_HOST", "127.0.0.1"),
        redis_port=int(os.getenv("SMARTMALL_TEST_REDIS_PORT", "6379")),
        redis_password=os.getenv("SMARTMALL_TEST_REDIS_PASSWORD", ""),
        redis_db=int(os.getenv("SMARTMALL_TEST_REDIS_DB", "0")),
        product_cache_key_prefix=os.getenv(
            "SMARTMALL_TEST_PRODUCT_CACHE_KEY_PREFIX",
            "smartmall:product:detail:",
        ),
        product_cache_ttl_seconds=int(
            os.getenv("SMARTMALL_TEST_PRODUCT_CACHE_TTL_SECONDS", "300")
        ),
        product_cache_ttl_jitter_seconds=int(
            os.getenv("SMARTMALL_TEST_PRODUCT_CACHE_TTL_JITTER_SECONDS", "60")
        ),
        product_cache_null_ttl_seconds=int(
            os.getenv("SMARTMALL_TEST_PRODUCT_CACHE_NULL_TTL_SECONDS", "30")
        ),
        order_idempotency_key_prefix=os.getenv(
            "SMARTMALL_TEST_ORDER_IDEMPOTENCY_KEY_PREFIX",
            "smartmall:order:idempotency:",
        ),
        rabbitmq_host=os.getenv("SMARTMALL_TEST_RABBITMQ_HOST", "127.0.0.1"),
        rabbitmq_port=int(os.getenv("SMARTMALL_TEST_RABBITMQ_PORT", "5672")),
        rabbitmq_management_port=int(
            os.getenv("SMARTMALL_TEST_RABBITMQ_MANAGEMENT_PORT", "15672")
        ),
        rabbitmq_username=os.getenv("SMARTMALL_TEST_RABBITMQ_USERNAME", "smartmall"),
        rabbitmq_password=os.getenv("SMARTMALL_TEST_RABBITMQ_PASSWORD", ""),
        rabbitmq_vhost=os.getenv("SMARTMALL_TEST_RABBITMQ_VHOST", "smartmall"),
        rabbitmq_payment_exchange=os.getenv(
            "SMARTMALL_TEST_PAYMENT_EXCHANGE", "smartmall.payment.exchange"
        ),
        rabbitmq_payment_routing_key=os.getenv(
            "SMARTMALL_TEST_PAYMENT_ROUTING_KEY", "payment.success"
        ),
        rabbitmq_payment_queue=os.getenv(
            "SMARTMALL_TEST_PAYMENT_QUEUE", "smartmall.order.payment-success.queue"
        ),
        rabbitmq_payment_dlq=os.getenv(
            "SMARTMALL_TEST_PAYMENT_DLQ", "smartmall.order.payment-success.dlq"
        ),
    )
