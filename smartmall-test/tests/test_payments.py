import time
from decimal import Decimal

import pytest

from clients.order_client import OrderClient
from clients.payment_client import PaymentClient
from utils.assertions import assert_error, assert_success
from utils.db import DataContext, DatabaseClient


pytestmark = [pytest.mark.api, pytest.mark.payment]


@pytest.mark.db
@pytest.mark.messaging
def test_payment_is_persisted_and_eventually_marks_order_paid(
    order_client: OrderClient,
    payment_client: PaymentClient,
    authenticated_user: dict,
    db: DatabaseClient,
    test_context: DataContext,
):
    test_context.set_inventory(1, 20)
    order = assert_success(
        order_client.create_order(
            authenticated_user["token"],
            [{"skuId": 1, "quantity": 2}],
        ),
        201,
    )

    payment = assert_success(
        payment_client.pay(authenticated_user["token"], order["id"]),
        201,
    )
    assert payment["orderId"] == order["id"]
    assert payment["status"] == "SUCCESS"
    assert Decimal(str(payment["amount"])) == Decimal("798.00")

    stored = db.get_payment_by_order_id(order["id"])
    assert stored is not None
    assert stored["id"] == payment["id"]
    assert stored["user_id"] == authenticated_user["user_id"]
    assert stored["status"] == "SUCCESS"
    assert stored["amount"] == Decimal("798.00")

    paid_order = wait_for_order_status(
        order_client,
        authenticated_user["token"],
        order["id"],
        "PAID",
    )
    assert paid_order["status"] == "PAID"
    assert db.count_status_logs(order["id"]) == 2
    consumed = db.get_consumed_message_for_order(order["id"])
    assert consumed is not None
    assert consumed["payment_id"] == payment["id"]
    assert consumed["event_type"] == "PAYMENT_SUCCESS"
    outbox = wait_for_outbox_status(db, payment["id"], "SENT")
    assert outbox["event_id"] == consumed["event_id"]

    queried = assert_success(
        payment_client.get_payment(authenticated_user["token"], order["id"])
    )
    assert queried["id"] == payment["id"]

    replay = assert_success(
        payment_client.pay(authenticated_user["token"], order["id"]),
        200,
    )
    assert replay["id"] == payment["id"]
    assert db.count_payments_for_order(order["id"]) == 1


def test_user_cannot_pay_or_read_another_users_order(
    order_client: OrderClient,
    payment_client: PaymentClient,
    user_factory,
    test_context: DataContext,
):
    owner = user_factory("payowner")
    other = user_factory("payother")
    test_context.set_inventory(2, 10)
    order = assert_success(
        order_client.create_order(owner["token"], [{"skuId": 2, "quantity": 1}]),
        201,
    )

    assert_error(payment_client.pay(other["token"], order["id"]), 404, "ORDER_NOT_FOUND")
    assert_error(
        payment_client.get_payment(other["token"], order["id"]),
        404,
        "ORDER_NOT_FOUND",
    )


def wait_for_order_status(
    order_client: OrderClient,
    token: str,
    order_id: int,
    expected_status: str,
    timeout_seconds: float = 5.0,
) -> dict:
    deadline = time.monotonic() + timeout_seconds
    last_order = None
    while time.monotonic() < deadline:
        last_order = assert_success(order_client.get_order(token, order_id))
        if last_order["status"] == expected_status:
            return last_order
        time.sleep(0.1)
    raise AssertionError(
        f"Order {order_id} did not become {expected_status} within {timeout_seconds}s; "
        f"last order={last_order}"
    )


def wait_for_outbox_status(
    db: DatabaseClient,
    payment_id: int,
    expected_status: str,
    timeout_seconds: float = 5.0,
) -> dict:
    deadline = time.monotonic() + timeout_seconds
    last_outbox = None
    while time.monotonic() < deadline:
        last_outbox = db.get_outbox_by_payment_id(payment_id)
        if last_outbox is not None and last_outbox["status"] == expected_status:
            return last_outbox
        time.sleep(0.1)
    raise AssertionError(
        f"Payment {payment_id} outbox did not become {expected_status} "
        f"within {timeout_seconds}s; last outbox={last_outbox}"
    )
