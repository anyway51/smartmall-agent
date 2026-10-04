from uuid import uuid4

from clients.base_client import BaseClient


class OrderClient(BaseClient):
    def create_order(
        self,
        token: str | None,
        items: list[dict],
        idempotency_key: str | None = None,
    ):
        key = idempotency_key or str(uuid4())
        return self.post(
            "/api/v1/orders",
            token=token,
            json={"items": items},
            headers={"Idempotency-Key": key},
        )

    def list_orders(self, token: str | None):
        return self.get("/api/v1/orders", token=token)

    def get_order(self, token: str | None, order_id: int):
        return self.get(f"/api/v1/orders/{order_id}", token=token)
