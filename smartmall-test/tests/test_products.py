import pytest

from clients.product_client import ProductClient
from utils.assertions import assert_error, assert_success


pytestmark = pytest.mark.api


def test_list_only_on_sale_products(product_client: ProductClient):
    response = product_client.list_products()

    products = assert_success(response)
    assert [product["id"] for product in products] == [1, 2, *range(4, 21)]
    assert all(product["name"] for product in products)


def test_filter_products_by_keyword(product_client: ProductClient):
    response = product_client.list_products(keyword="headphones")

    products = assert_success(response)
    assert len(products) == 1
    assert products[0]["id"] == 2


def test_product_detail_contains_only_active_skus(product_client: ProductClient):
    response = product_client.get_product(1)

    product = assert_success(response)
    assert product["id"] == 1
    assert [sku["id"] for sku in product["skus"]] == [1, 2]
    assert all(float(sku["price"]) > 0 for sku in product["skus"])


def test_offline_product_is_hidden(product_client: ProductClient):
    response = product_client.get_product(3)

    assert_error(response, 404, "PRODUCT_NOT_FOUND")


def test_invalid_product_id_is_rejected(product_client: ProductClient):
    response = product_client.get_product(0)

    assert_error(response, 400, "INVALID_REQUEST")
