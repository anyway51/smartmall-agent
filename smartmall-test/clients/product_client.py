from clients.base_client import BaseClient


class ProductClient(BaseClient):
    def list_products(self, keyword: str | None = None):
        params = {"keyword": keyword} if keyword is not None else None
        return self.get("/api/v1/products", params=params)

    def get_product(self, product_id: int):
        return self.get(f"/api/v1/products/{product_id}")
