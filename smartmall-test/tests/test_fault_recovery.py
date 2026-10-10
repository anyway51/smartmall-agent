import os
import subprocess
import time

import pika
import pytest
import requests
from redis import Redis

from clients.order_client import OrderClient
from clients.payment_client import PaymentClient
from config.settings import Settings
from utils.assertions import assert_success
from utils.db import DataContext, DatabaseClient


RUN_FAULT_TESTS = os.getenv("SMARTMALL_RUN_FAULT_TESTS", "false").lower() == "true"

pytestmark = [
    pytest.mark.fault,
    pytest.mark.skipif(
        not RUN_FAULT_TESTS,
        reason="Set SMARTMALL_RUN_FAULT_TESTS=true to run disruptive Docker tests",
    ),
]


@pytest.mark.api
@pytest.mark.cache
def test_product_query_falls_back_to_mysql_while_redis_is_stopped(
    redis_client: Redis,
    settings: Settings,
):
    cache_key = f"{settings.product_cache_key_prefix}1"
    redis_client.delete(cache_key)

    _docker("stop", "smartmall-redis")
    try:
        response = requests.get(
            f"{settings.base_url}/api/v1/products/1",
            timeout=max(settings.http_timeout, 15),
        )
        product = assert_success(response)
        assert product["id"] == 1
    finally:
        _docker("start", "smartmall-redis")
        _wait_for_redis(redis_client)

    recovered_product = _wait_for_product(settings, 1)
    assert recovered_product["id"] == 1


@pytest.mark.api
@pytest.mark.db
@pytest.mark.messaging
def test_outbox_recovers_after_rabbitmq_restart(
    order_client: OrderClient,
    payment_client: PaymentClient,
    authenticated_user: dict,
    db: DatabaseClient,
    settings: Settings,
    test_context: DataContext,
):
    test_context.set_inventory(2, 10)
    order = assert_success(
        order_client.create_order(
            authenticated_user["token"],
            [{"skuId": 2, "quantity": 1}],
        ),
        201,
    )

    _docker("stop", "smartmall-rabbitmq")
    try:
        payment = assert_success(
            payment_client.pay(authenticated_user["token"], order["id"]),
            201,
        )
        assert payment["status"] == "SUCCESS"
        current_order = assert_success(
            order_client.get_order(authenticated_user["token"], order["id"])
        )
        assert current_order["status"] == "PENDING_PAYMENT"
        interrupted = _wait_for_outbox_attempt(db, payment["id"])
        assert interrupted["status"] in {"PENDING", "PROCESSING"}
    finally:
        _docker("start", "smartmall-rabbitmq")
        _wait_for_rabbitmq(settings)

    paid = _wait_for_order_status(
        order_client,
        authenticated_user["token"],
        order["id"],
        "PAID",
        timeout_seconds=40,
    )
    assert paid["status"] == "PAID"
    sent = _wait_for_outbox_status(db, payment["id"], "SENT", timeout_seconds=10)
    assert sent["attempts"] >= 1
    consumed = db.get_consumed_message_for_order(order["id"])
    assert consumed is not None
    assert consumed["event_id"] == sent["event_id"]


def _docker(action: str, container: str) -> None:
    completed = subprocess.run(
        ["docker", action, container],
        capture_output=True,
        text=True,
        timeout=60,
        check=False,
    )
    if completed.returncode != 0:
        raise AssertionError(
            f"docker {action} {container} failed: "
            f"{completed.stderr.strip() or completed.stdout.strip()}"
        )


def _wait_for_redis(client: Redis, timeout_seconds: float = 30.0) -> None:
    deadline = time.monotonic() + timeout_seconds
    last_error = None
    while time.monotonic() < deadline:
        try:
            if client.ping():
                return
        except Exception as exception:
            last_error = exception
        time.sleep(0.5)
    raise AssertionError(f"Redis did not recover within {timeout_seconds}s: {last_error}")


def _wait_for_product(
    settings: Settings,
    product_id: int,
    timeout_seconds: float = 30.0,
) -> dict:
    deadline = time.monotonic() + timeout_seconds
    last_error = None
    while time.monotonic() < deadline:
        try:
            response = requests.get(
                f"{settings.base_url}/api/v1/products/{product_id}",
                timeout=max(settings.http_timeout, 10),
            )
            return assert_success(response)
        except (requests.RequestException, AssertionError) as exception:
            last_error = exception
        time.sleep(0.5)
    raise AssertionError(
        f"Product API did not recover within {timeout_seconds}s: {last_error}"
    )


def _wait_for_rabbitmq(settings: Settings, timeout_seconds: float = 40.0) -> None:
    deadline = time.monotonic() + timeout_seconds
    last_error = None
    while time.monotonic() < deadline:
        connection = None
        try:
            connection = pika.BlockingConnection(
                pika.ConnectionParameters(
                    host=settings.rabbitmq_host,
                    port=settings.rabbitmq_port,
                    virtual_host=settings.rabbitmq_vhost,
                    credentials=pika.PlainCredentials(
                        settings.rabbitmq_username,
                        settings.rabbitmq_password,
                    ),
                    socket_timeout=2,
                )
            )
            return
        except Exception as exception:
            last_error = exception
        finally:
            if connection is not None and connection.is_open:
                connection.close()
        time.sleep(0.5)
    raise AssertionError(f"RabbitMQ did not recover within {timeout_seconds}s: {last_error}")


def _wait_for_outbox_attempt(
    db: DatabaseClient,
    payment_id: int,
    timeout_seconds: float = 10.0,
) -> dict:
    deadline = time.monotonic() + timeout_seconds
    last_outbox = None
    while time.monotonic() < deadline:
        last_outbox = db.get_outbox_by_payment_id(payment_id)
        if last_outbox is not None and (
            last_outbox["attempts"] >= 1 or last_outbox["status"] == "PROCESSING"
        ):
            return last_outbox
        time.sleep(0.2)
    raise AssertionError(
        f"Outbox did not attempt delivery within {timeout_seconds}s; "
        f"last outbox={last_outbox}"
    )


def _wait_for_order_status(
    order_client: OrderClient,
    token: str,
    order_id: int,
    expected_status: str,
    timeout_seconds: float,
) -> dict:
    deadline = time.monotonic() + timeout_seconds
    last_order = None
    while time.monotonic() < deadline:
        last_order = assert_success(order_client.get_order(token, order_id))
        if last_order["status"] == expected_status:
            return last_order
        time.sleep(0.2)
    raise AssertionError(
        f"Order {order_id} did not become {expected_status} within "
        f"{timeout_seconds}s; last order={last_order}"
    )


def _wait_for_outbox_status(
    db: DatabaseClient,
    payment_id: int,
    expected_status: str,
    timeout_seconds: float,
) -> dict:
    deadline = time.monotonic() + timeout_seconds
    last_outbox = None
    while time.monotonic() < deadline:
        last_outbox = db.get_outbox_by_payment_id(payment_id)
        if last_outbox is not None and last_outbox["status"] == expected_status:
            return last_outbox
        time.sleep(0.2)
    raise AssertionError(
        f"Payment {payment_id} outbox did not become {expected_status} within "
        f"{timeout_seconds}s; last outbox={last_outbox}"
    )
