import pytest

from clients.order_client import OrderClient
from utils.assertions import assert_error
from utils.db import DataContext, DatabaseClient


pytestmark = [pytest.mark.api, pytest.mark.db, pytest.mark.transaction]


def test_insufficient_stock_rolls_back_entire_order(
    order_client: OrderClient,
    authenticated_user: dict,
    db: DatabaseClient,
    test_context: DataContext,
):
    test_context.set_inventory(1, 10)
    test_context.set_inventory(3, 1)
    orders_before = db.count_orders_for_user(authenticated_user["user_id"])

    response = order_client.create_order(
        authenticated_user["token"],
        [
            {"skuId": 1, "quantity": 2},
            {"skuId": 3, "quantity": 2},
        ],
    )

    assert_error(response, 409, "INSUFFICIENT_STOCK")
    assert db.get_inventory(1)["available_quantity"] == 10
    assert db.get_inventory(3)["available_quantity"] == 1
    assert db.count_orders_for_user(authenticated_user["user_id"]) == orders_before
    assert db.scalar(
        "SELECT COUNT(*) FROM order_item oi "
        "JOIN customer_order co ON co.id = oi.order_id WHERE co.user_id = %s",
        (authenticated_user["user_id"],),
    ) == 0
    assert db.scalar(
        "SELECT COUNT(*) FROM inventory_log il "
        "JOIN customer_order co ON co.id = il.order_id WHERE co.user_id = %s",
        (authenticated_user["user_id"],),
    ) == 0
    assert db.scalar(
        "SELECT COUNT(*) FROM order_status_log osl "
        "JOIN customer_order co ON co.id = osl.order_id WHERE co.user_id = %s",
        (authenticated_user["user_id"],),
    ) == 0
