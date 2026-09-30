from clients.base_client import BaseClient


class InventoryClient(BaseClient):
    def get_inventory(self, sku_id: int):
        return self.get(f"/api/v1/inventory/skus/{sku_id}")
