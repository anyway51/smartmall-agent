import json
import time
from datetime import datetime
from uuid import uuid4

import pika
import pytest
from pika.adapters.blocking_connection import BlockingConnection

from config.settings import Settings
from utils.db import DatabaseClient


pytestmark = [pytest.mark.messaging, pytest.mark.reliability]


@pytest.mark.db
def test_permanently_failing_event_is_retried_then_dead_lettered(
    rabbit_connection: BlockingConnection,
    settings: Settings,
    db: DatabaseClient,
):
    channel = rabbit_connection.channel()
    event_id = f"poison-{uuid4()}"
    event = {
        "eventId": event_id,
        "paymentId": 9_000_000_001,
        "orderId": 9_000_000_001,
        "paidAmount": "1.00",
        "paidAt": datetime.now().isoformat(timespec="milliseconds"),
    }
    try:
        dlq_state = channel.queue_declare(
            queue=settings.rabbitmq_payment_dlq,
            passive=True,
        )
        assert dlq_state.method.message_count == 0, (
            "Payment DLQ must be empty before this test; inspect existing dead letters first"
        )

        channel.basic_publish(
            exchange=settings.rabbitmq_payment_exchange,
            routing_key=settings.rabbitmq_payment_routing_key,
            body=json.dumps(event).encode("utf-8"),
            properties=pika.BasicProperties(
                content_type="application/json",
                delivery_mode=2,
                headers={
                    "__TypeId__": "com.smartmall.payment.messaging.PaymentSuccessEvent"
                },
            ),
            mandatory=True,
        )

        method, properties, body = wait_for_dead_letter(
            channel,
            settings.rabbitmq_payment_dlq,
            event_id,
        )
        dead_event = json.loads(body)
        assert dead_event["eventId"] == event_id
        assert properties.headers["x-smartmall-retry-attempt"] == 3
        assert properties.headers["x-death"][0]["queue"] == settings.rabbitmq_payment_queue
        assert db.count_consumed_messages(event_id) == 0
        channel.basic_ack(method.delivery_tag)
    finally:
        channel.close()


def wait_for_dead_letter(channel, queue_name: str, event_id: str, timeout: float = 8.0):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        method, properties, body = channel.basic_get(queue=queue_name, auto_ack=False)
        if method is None:
            time.sleep(0.1)
            continue
        payload = json.loads(body)
        if payload.get("eventId") == event_id:
            return method, properties, body
        channel.basic_nack(method.delivery_tag, requeue=True)
        raise AssertionError(
            f"DLQ contained an unrelated event {payload.get('eventId')}; inspect it before retrying"
        )
    raise AssertionError(f"Event {event_id} did not reach {queue_name} within {timeout}s")
