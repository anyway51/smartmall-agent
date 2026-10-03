import json
import time

import pytest
from redis import Redis

from clients.product_client import ProductClient
from config.settings import Settings
from utils.assertions import assert_error, assert_success


pytestmark = [pytest.mark.api, pytest.mark.cache]


def product_cache_key(settings: Settings, product_id: int) -> str:
    return f"{settings.product_cache_key_prefix}{product_id}"


def test_product_detail_miss_populates_redis_with_randomized_ttl(
    product_client: ProductClient,
    redis_client: Redis,
    settings: Settings,
):
    key = product_cache_key(settings, 1)
    redis_client.delete(key)

    try:
        product = assert_success(product_client.get_product(1))
        cached_product = json.loads(redis_client.get(key))
        ttl = redis_client.ttl(key)

        assert cached_product == product
        assert settings.product_cache_ttl_seconds - 2 <= ttl
        assert ttl <= (
            settings.product_cache_ttl_seconds
            + settings.product_cache_ttl_jitter_seconds
        )
    finally:
        redis_client.delete(key)


def test_product_detail_cache_hit_is_served_from_redis(
    product_client: ProductClient,
    redis_client: Redis,
    settings: Settings,
):
    key = product_cache_key(settings, 1)
    redis_client.delete(key)

    try:
        product = assert_success(product_client.get_product(1))
        product["name"] = "V2 cache-hit sentinel"
        redis_client.set(key, json.dumps(product), ex=60)

        cached_response = assert_success(product_client.get_product(1))

        assert cached_response["name"] == "V2 cache-hit sentinel"
    finally:
        redis_client.delete(key)


def test_missing_product_is_negative_cached_for_a_short_time(
    product_client: ProductClient,
    redis_client: Redis,
    settings: Settings,
):
    missing_product_id = 999_999_999
    key = product_cache_key(settings, missing_product_id)
    redis_client.delete(key)

    try:
        assert_error(
            product_client.get_product(missing_product_id),
            404,
            "PRODUCT_NOT_FOUND",
        )
        cached_value = redis_client.get(key)
        ttl = redis_client.ttl(key)

        assert cached_value is not None
        assert 0 < ttl <= settings.product_cache_null_ttl_seconds

        assert_error(
            product_client.get_product(missing_product_id),
            404,
            "PRODUCT_NOT_FOUND",
        )
    finally:
        redis_client.delete(key)


def test_expired_product_cache_is_rebuilt_from_mysql(
    product_client: ProductClient,
    redis_client: Redis,
    settings: Settings,
):
    key = product_cache_key(settings, 1)
    redis_client.delete(key)

    try:
        original_product = assert_success(product_client.get_product(1))
        redis_client.expire(key, 1)
        time.sleep(1.2)
        assert redis_client.exists(key) == 0

        rebuilt_product = assert_success(product_client.get_product(1))

        assert rebuilt_product == original_product
        assert redis_client.exists(key) == 1
        assert redis_client.ttl(key) >= settings.product_cache_ttl_seconds - 2
    finally:
        redis_client.delete(key)
