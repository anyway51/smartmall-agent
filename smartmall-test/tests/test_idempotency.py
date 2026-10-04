from concurrent.futures import ThreadPoolExecutor
from uuid import uuid4

import pytest
import requests
from redis import Redis

from clients.order_client import OrderClient
from config.settings import Settings
from utils.assertions import assert_error, assert_success
from utils.db import DataContext, DatabaseClient


pytestmark = [
    pytest.mark.api,
    pytest.mark.db,
    pytest.mark.idempotency,
]


def redis_key(settings: Settings, user_id: int, idempotency_key: str) -> str:
    return f"{settings.order_idempotency_key_prefix}{user_id}:{idempotency_key}"


def test_same_idempotency_key_replays_order_without_deducting_twice(
    order_client: OrderClient,
    authenticated_user: dict,
    db: DatabaseClient,
    redis_client: Redis,
    settings: Settings,
    test_context: DataContext,
):
    test_context.set_inventory(1, 10)
    key = str(uuid4())
    state_key = redis_key(settings, authenticated_user["user_id"], key)
    redis_client.delete(state_key)

    try:
        first_response = order_client.create_order(
            authenticated_user["token"],
            [{"skuId": 1, "quantity": 2}],
            key,
        )
        replay_response = order_client.create_order(
            authenticated_user["token"],
            [{"skuId": 1, "quantity": 2}],
            key,
        )

        first = assert_success(first_response, 201)
        replay = assert_success(replay_response, 200)
        assert replay["id"] == first["id"]
        assert replay["orderNo"] == first["orderNo"]
        assert db.count_orders_by_idempotency_key(
            authenticated_user["user_id"], key
        ) == 1
        assert db.get_inventory(1)["available_quantity"] == 8
        assert db.count_inventory_logs(first["id"]) == 1

        redis_state = redis_client.get(state_key)
        assert redis_state is not None
        assert redis_state.startswith("COMPLETED|")
        assert redis_state.endswith(f"|{first['id']}")
        assert redis_client.ttl(state_key) > 0
    finally:
        redis_client.delete(state_key)


def test_same_key_with_different_payload_is_rejected(
    order_client: OrderClient,
    authenticated_user: dict,
    db: DatabaseClient,
    redis_client: Redis,
    settings: Settings,
    test_context: DataContext,
):
    test_context.set_inventory(1, 10)
    key = str(uuid4())
    state_key = redis_key(settings, authenticated_user["user_id"], key)
    redis_client.delete(state_key)

    try:
        assert_success(
            order_client.create_order(
                authenticated_user["token"],
                [{"skuId": 1, "quantity": 1}],
                key,
            ),
            201,
        )
        changed = order_client.create_order(
            authenticated_user["token"],
            [{"skuId": 1, "quantity": 2}],
            key,
        )

        assert_error(changed, 409, "IDEMPOTENCY_KEY_REUSED")
        assert db.count_orders_by_idempotency_key(
            authenticated_user["user_id"], key
        ) == 1
        assert db.get_inventory(1)["available_quantity"] == 9
    finally:
        redis_client.delete(state_key)


@pytest.mark.concurrency
def test_concurrent_retries_create_only_one_order(
    authenticated_user: dict,
    db: DatabaseClient,
    redis_client: Redis,
    settings: Settings,
    test_context: DataContext,
):
    test_context.set_inventory(1, 10)
    key = str(uuid4())
    state_key = redis_key(settings, authenticated_user["user_id"], key)
    redis_client.delete(state_key)
    headers = {
        "Authorization": f"Bearer {authenticated_user['token']}",
        "Idempotency-Key": key,
    }
    body = {"items": [{"skuId": 1, "quantity": 1}]}

    def create_order():
        return requests.post(
            f"{settings.base_url}/api/v1/orders",
            headers=headers,
            json=body,
            timeout=settings.http_timeout,
        )

    try:
        with ThreadPoolExecutor(max_workers=20) as executor:
            responses = list(executor.map(lambda _: create_order(), range(20)))

        assert {response.status_code for response in responses} <= {200, 201}
        orders = [response.json()["data"] for response in responses]
        assert len({order["id"] for order in orders}) == 1
        assert sum(response.status_code == 201 for response in responses) == 1
        assert db.count_orders_by_idempotency_key(
            authenticated_user["user_id"], key
        ) == 1
        assert db.get_inventory(1)["available_quantity"] == 9
        assert db.count_inventory_logs(orders[0]["id"]) == 1
    finally:
        redis_client.delete(state_key)


def test_order_creation_requires_idempotency_key(
    authenticated_user: dict,
    settings: Settings,
):
    response = requests.post(
        f"{settings.base_url}/api/v1/orders",
        headers={"Authorization": f"Bearer {authenticated_user['token']}"},
        json={"items": [{"skuId": 1, "quantity": 1}]},
        timeout=settings.http_timeout,
    )

    assert_error(response, 400, "INVALID_REQUEST")
