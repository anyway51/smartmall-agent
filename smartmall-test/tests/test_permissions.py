import pytest

from clients.auth_client import AuthClient
from clients.order_client import OrderClient
from utils.assertions import assert_error, assert_success
from utils.db import DataContext


pytestmark = [pytest.mark.api, pytest.mark.security]


@pytest.mark.parametrize("token", [None, "not-a-valid-jwt"])
def test_me_requires_valid_token(auth_client: AuthClient, token: str | None):
    response = auth_client.get_current_user(token)

    assert_error(response, 401, "UNAUTHORIZED")


def test_order_endpoints_require_authentication(order_client: OrderClient):
    list_response = order_client.list_orders(None)
    create_response = order_client.create_order(None, [{"skuId": 1, "quantity": 1}])

    assert_error(list_response, 401, "UNAUTHORIZED")
    assert_error(create_response, 401, "UNAUTHORIZED")


def test_user_cannot_read_another_users_order(
    order_client: OrderClient,
    user_factory,
    test_context: DataContext,
):
    owner = user_factory("owner")
    other_user = user_factory("other")
    test_context.set_inventory(1, 20)
    order = assert_success(
        order_client.create_order(owner["token"], [{"skuId": 1, "quantity": 1}]),
        201,
    )

    response = order_client.get_order(other_user["token"], order["id"])

    assert_error(response, 404, "ORDER_NOT_FOUND")
