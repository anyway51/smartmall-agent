from clients.base_client import BaseClient


class PaymentClient(BaseClient):
    def pay(self, token: str | None, order_id: int):
        return self.post(f"/api/v1/orders/{order_id}/payments", token=token)

    def get_payment(self, token: str | None, order_id: int):
        return self.get(f"/api/v1/orders/{order_id}/payments", token=token)
