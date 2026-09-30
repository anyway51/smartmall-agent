from decimal import Decimal

import pytest

from clients.order_client import OrderClient
from utils.assertions import assert_error, assert_success
from utils.db import DataContext, DatabaseClient


pytestmark = pytest.mark.api


@pytest.mark.db
def test_create_order_uses_database_price_and_persists_all_records(
    order_client: OrderClient,
    authenticated_user: dict,
    db: DatabaseClient,
    test_context: DataContext,
):
    test_context.set_inventory(1, 20)

    response = order_client.create_order(
        authenticated_user["token"],
        [{"skuId": 1, "quantity": 2}],
    )

    order = assert_success(response, 201)
    assert order["status"] == "PENDING_PAYMENT"
    assert Decimal(str(order["totalAmount"])) == Decimal("798.00")
    assert len(order["items"]) == 1
    assert Decimal(str(order["items"][0]["unitPrice"])) == Decimal("399.00")
    assert order["items"][0]["quantity"] == 2

    stored_order = db.get_order_by_no(order["orderNo"])
    assert stored_order is not None
    assert stored_order["user_id"] == authenticated_user["user_id"]
    assert stored_order["status"] == "PENDING_PAYMENT"
    assert stored_order["total_amount"] == Decimal("798.00")

    stored_items = db.get_order_items(stored_order["id"])
    assert len(stored_items) == 1
    assert stored_items[0]["sku_id"] == 1
    assert stored_items[0]["quantity"] == 2
    assert stored_items[0]["line_amount"] == Decimal("798.00")
    assert db.get_inventory(1)["available_quantity"] == 18
    assert db.count_inventory_logs(stored_order["id"]) == 1
    assert db.count_status_logs(stored_order["id"]) == 1


def test_list_and_get_own_order(
    order_client: OrderClient,
    authenticated_user: dict,
    test_context: DataContext,
):
    test_context.set_inventory(2, 10)
    created = assert_success(
        order_client.create_order(
            authenticated_user["token"],
            [{"skuId": 2, "quantity": 1}],
        ),
        201,
    )

    orders = assert_success(order_client.list_orders(authenticated_user["token"]))
    assert created["id"] in [order["id"] for order in orders]

    detail = assert_success(
        order_client.get_order(authenticated_user["token"], created["id"])
    )
    assert detail["orderNo"] == created["orderNo"]
    assert detail["items"][0]["skuId"] == 2


@pytest.mark.parametrize("quantity", [0, -1, 100])
def test_invalid_order_quantity_is_rejected(
    order_client: OrderClient,
    authenticated_user: dict,
    quantity: int,
):
    response = order_client.create_order(
        authenticated_user["token"],
        [{"skuId": 1, "quantity": quantity}],
    )

    assert_error(response, 400, "INVALID_REQUEST")


def test_empty_order_is_rejected(order_client: OrderClient, authenticated_user: dict):
    response = order_client.create_order(authenticated_user["token"], [])

    assert_error(response, 400, "INVALID_REQUEST")


def test_duplicate_sku_is_rejected(order_client: OrderClient, authenticated_user: dict):
    response = order_client.create_order(
        authenticated_user["token"],
        [
            {"skuId": 1, "quantity": 1},
            {"skuId": 1, "quantity": 2},
        ],
    )

    assert_error(response, 400, "DUPLICATE_SKU")


def test_unknown_sku_is_rejected(order_client: OrderClient, authenticated_user: dict):
    response = order_client.create_order(
        authenticated_user["token"],
        [{"skuId": 999999, "quantity": 1}],
    )

    assert_error(response, 404, "SKU_NOT_FOUND")
