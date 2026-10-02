from uuid import uuid4

import pytest
import requests
from pika.adapters.blocking_connection import BlockingConnection
from redis import Redis

from config.settings import Settings


pytestmark = pytest.mark.infrastructure


def test_actuator_reports_v2_dependencies_healthy(settings: Settings):
    response = requests.get(
        f"{settings.base_url}/actuator/health",
        timeout=settings.http_timeout,
    )

    assert response.status_code == 200
    body = response.json()
    assert body["status"] == "UP"
    assert body["components"]["db"]["status"] == "UP"
    assert body["components"]["redis"]["status"] == "UP"
    assert body["components"]["rabbit"]["status"] == "UP"


def test_redis_round_trip_without_leaving_test_data(redis_client: Redis):
    key = f"smartmall:test:infrastructure:{uuid4().hex}"

    try:
        assert redis_client.set(key, "ready", ex=10)
        assert redis_client.get(key) == "ready"
    finally:
        redis_client.delete(key)

    assert redis_client.exists(key) == 0


def test_rabbitmq_round_trip_with_temporary_queue(
    rabbit_connection: BlockingConnection,
):
    channel = rabbit_connection.channel()
    queue = channel.queue_declare(queue="", exclusive=True, auto_delete=True).method.queue
    payload = f"v2-infrastructure-{uuid4().hex}".encode()

    try:
        channel.basic_publish(exchange="", routing_key=queue, body=payload)
        method, _, body = channel.basic_get(queue=queue, auto_ack=False)

        assert method is not None
        assert body == payload
        channel.basic_ack(method.delivery_tag)
    finally:
        if channel.is_open:
            channel.queue_delete(queue=queue)
            channel.close()
