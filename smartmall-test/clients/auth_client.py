from clients.base_client import BaseClient


class AuthClient(BaseClient):
    def register(self, username: str, password: str, display_name: str):
        return self.post(
            "/api/v1/auth/register",
            json={
                "username": username,
                "password": password,
                "displayName": display_name,
            },
        )

    def login(self, username: str, password: str):
        return self.post(
            "/api/v1/auth/login",
            json={"username": username, "password": password},
        )

    def get_current_user(self, token: str | None = None):
        return self.get("/api/v1/users/me", token=token)
