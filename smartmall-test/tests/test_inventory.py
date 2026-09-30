import pytest

from clients.inventory_client import InventoryClient
from utils.assertions import assert_error, assert_success


pytestmark = pytest.mark.api


def test_get_inventory_for_active_sku(inventory_client: InventoryClient):
    response = inventory_client.get_inventory(1)

    inventory = assert_success(response)
    assert inventory["skuId"] == 1
    assert inventory["availableQuantity"] >= 0
    assert inventory["updatedAt"]


def test_missing_inventory_returns_not_found(inventory_client: InventoryClient):
    response = inventory_client.get_inventory(999999)

    assert_error(response, 404, "INVENTORY_NOT_FOUND")


def test_invalid_sku_id_is_rejected(inventory_client: InventoryClient):
    response = inventory_client.get_inventory(0)

    assert_error(response, 400, "INVALID_REQUEST")
