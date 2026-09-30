from collections.abc import Callable, Iterator
from typing import Any

import pytest
import requests

from clients.auth_client import AuthClient
from clients.inventory_client import InventoryClient
from clients.order_client import OrderClient
from clients.product_client import ProductClient
from config.settings import Settings, get_settings
from utils.assertions import assert_success
from utils.data_factory import user_payload
from utils.db import DataContext, DatabaseClient


@pytest.fixture(scope="session")
def settings() -> Settings:
    return get_settings()


@pytest.fixture(scope="session")
def db(settings: Settings) -> Iterator[DatabaseClient]:
    try:
        client = DatabaseClient(settings)
    except Exception as exception:
        pytest.fail(
            f"Cannot connect to SmartMall MySQL at {settings.db_host}:{settings.db_port}. "
            f"Start Docker Desktop and smartmall-mysql first. Original error: {exception}",
            pytrace=False,
        )
    yield client
    client.close()


@pytest.fixture(scope="session", autouse=True)
def verify_test_environment(settings: Settings, db: DatabaseClient) -> None:
    try:
        response = requests.get(
            f"{settings.base_url}/actuator/health",
            timeout=settings.http_timeout,
        )
    except requests.RequestException as exception:
        pytest.fail(
            f"SmartMall backend is unavailable at {settings.base_url}. "
            f"Run SmartMallApplication in IDEA first. Original error: {exception}",
            pytrace=False,
        )
    if response.status_code != 200 or response.json().get("status") != "UP":
        pytest.fail(
            f"SmartMall health check failed: status={response.status_code}, body={response.text}",
            pytrace=False,
        )
    assert db.scalar("SELECT 1") == 1


@pytest.fixture(scope="session")
def auth_client(settings: Settings) -> Iterator[AuthClient]:
    client = AuthClient(settings.base_url, settings.http_timeout)
    yield client
    client.close()


@pytest.fixture(scope="session")
def product_client(settings: Settings) -> Iterator[ProductClient]:
    client = ProductClient(settings.base_url, settings.http_timeout)
    yield client
    client.close()


@pytest.fixture(scope="session")
def inventory_client(settings: Settings) -> Iterator[InventoryClient]:
    client = InventoryClient(settings.base_url, settings.http_timeout)
    yield client
    client.close()


@pytest.fixture(scope="session")
def order_client(settings: Settings) -> Iterator[OrderClient]:
    client = OrderClient(settings.base_url, settings.http_timeout)
    yield client
    client.close()


@pytest.fixture
def test_context(db: DatabaseClient) -> Iterator[DataContext]:
    context = DataContext(db)
    try:
        yield context
    finally:
        context.cleanup()


@pytest.fixture
def user_factory(
    auth_client: AuthClient,
    test_context: DataContext,
) -> Callable[[str], dict[str, Any]]:
    def create(prefix: str = "auto") -> dict[str, Any]:
        user = user_payload(prefix)
        test_context.track_username(user["username"])
        response = auth_client.register(
            user["username"],
            user["password"],
            user["display_name"],
        )
        auth_data = assert_success(response, 201)
        return {
            **user,
            "user_id": auth_data["user"]["id"],
            "token": auth_data["accessToken"],
        }

    return create


@pytest.fixture
def authenticated_user(user_factory) -> dict[str, Any]:
    return user_factory("auth")
