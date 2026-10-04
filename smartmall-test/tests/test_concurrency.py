from concurrent.futures import ThreadPoolExecutor
from uuid import uuid4

import pytest
import requests
from redis import Redis

from clients.product_client import ProductClient
from config.settings import Settings
from utils.assertions import assert_success
from utils.db import DataContext, DatabaseClient


pytestmark = [pytest.mark.api, pytest.mark.db, pytest.mark.concurrency]


def test_concurrent_orders_do_not_oversell_inventory(
    authenticated_user: dict,
    db: DatabaseClient,
    redis_client: Redis,
    settings: Settings,
    test_context: DataContext,
):
    test_context.set_inventory(1, 5)
    keys = [str(uuid4()) for _ in range(20)]
    redis_keys = [
        f"{settings.order_idempotency_key_prefix}{authenticated_user['user_id']}:{key}"
        for key in keys
    ]
    redis_client.delete(*redis_keys)

    def create_order(key: str):
        return requests.post(
            f"{settings.base_url}/api/v1/orders",
            headers={
                "Authorization": f"Bearer {authenticated_user['token']}",
                "Idempotency-Key": key,
            },
            json={"items": [{"skuId": 1, "quantity": 1}]},
            timeout=settings.http_timeout,
        )

    try:
        with ThreadPoolExecutor(max_workers=20) as executor:
            responses = list(executor.map(create_order, keys))

        successful = [response for response in responses if response.status_code == 201]
        rejected = [response for response in responses if response.status_code == 409]

        assert len(successful) == 5
        assert len(rejected) == 15
        assert all(
            response.json()["code"] == "INSUFFICIENT_STOCK"
            for response in rejected
        )
        assert db.get_inventory(1)["available_quantity"] == 0
        assert db.count_orders_for_user(authenticated_user["user_id"]) == 5
        successful_order_ids = [response.json()["data"]["id"] for response in successful]
        assert sum(db.count_inventory_logs(order_id) for order_id in successful_order_ids) == 5
    finally:
        redis_client.delete(*redis_keys)


@pytest.mark.cache
def test_concurrent_cold_product_requests_rebuild_one_shared_cache_entry(
    product_client: ProductClient,
    redis_client: Redis,
    settings: Settings,
):
    product_id = 1
    cache_key = f"{settings.product_cache_key_prefix}{product_id}"
    lock_key = f"smartmall:lock:product:detail:{product_id}"
    redis_client.delete(cache_key, lock_key)

    def get_product():
        return requests.get(
            f"{settings.base_url}/api/v1/products/{product_id}",
            timeout=settings.http_timeout,
        )

    try:
        with ThreadPoolExecutor(max_workers=20) as executor:
            responses = list(executor.map(lambda _: get_product(), range(20)))

        assert all(response.status_code == 200 for response in responses)
        products = [response.json()["data"] for response in responses]
        assert all(product == products[0] for product in products)
        assert redis_client.exists(cache_key) == 1
        assert redis_client.exists(lock_key) == 0
    finally:
        redis_client.delete(cache_key, lock_key)
