from typing import Any

import requests


class BaseClient:
    def __init__(self, base_url: str, timeout: float = 5.0):
        self.base_url = base_url.rstrip("/")
        self.timeout = timeout
        self.session = requests.Session()
        self.session.headers.update({"Accept": "application/json"})

    def close(self) -> None:
        self.session.close()

    def request(
        self,
        method: str,
        path: str,
        *,
        token: str | None = None,
        params: dict[str, Any] | None = None,
        json: Any = None,
        headers: dict[str, str] | None = None,
    ) -> requests.Response:
        request_headers = dict(headers or {})
        if token:
            request_headers["Authorization"] = f"Bearer {token}"
        return self.session.request(
            method=method,
            url=f"{self.base_url}{path}",
            headers=request_headers,
            params=params,
            json=json,
            timeout=self.timeout,
        )

    def get(self, path: str, *, token: str | None = None, params: dict | None = None):
        return self.request("GET", path, token=token, params=params)

    def post(
        self,
        path: str,
        *,
        token: str | None = None,
        json: Any = None,
        headers: dict[str, str] | None = None,
    ):
        return self.request("POST", path, token=token, json=json, headers=headers)
