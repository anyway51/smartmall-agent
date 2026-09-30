import pytest

from clients.auth_client import AuthClient
from utils.assertions import assert_error, assert_success
from utils.data_factory import DEFAULT_PASSWORD, unique_username
from utils.db import DataContext, DatabaseClient


pytestmark = [pytest.mark.api, pytest.mark.security]


@pytest.mark.db
def test_register_stores_bcrypt_hash_and_returns_safe_user(
    auth_client: AuthClient,
    db: DatabaseClient,
    test_context: DataContext,
):
    username = unique_username("register")
    test_context.track_username(username)

    response = auth_client.register(username, DEFAULT_PASSWORD, "Registered User")

    data = assert_success(response, 201)
    assert data["tokenType"] == "Bearer"
    assert data["accessToken"].count(".") == 2
    assert data["expiresIn"] == 3600
    assert data["user"]["username"] == username
    assert "password" not in data["user"]
    assert "passwordHash" not in data["user"]

    stored_user = db.get_user_by_username(username)
    assert stored_user is not None
    assert stored_user["password_hash"] != DEFAULT_PASSWORD
    assert stored_user["password_hash"].startswith(("$2a$", "$2b$", "$2y$"))
    assert stored_user["status"] == "ACTIVE"


def test_existing_user_can_login_and_call_me(
    auth_client: AuthClient,
    authenticated_user: dict,
):
    login_response = auth_client.login(
        authenticated_user["username"],
        authenticated_user["password"],
    )
    login_data = assert_success(login_response)

    me_response = auth_client.get_current_user(login_data["accessToken"])
    me = assert_success(me_response)
    assert me["id"] == authenticated_user["user_id"]
    assert me["username"] == authenticated_user["username"]
    assert "password" not in me
    assert "passwordHash" not in me


def test_duplicate_username_is_rejected(
    auth_client: AuthClient,
    test_context: DataContext,
):
    username = unique_username("duplicate")
    test_context.track_username(username)
    assert_success(auth_client.register(username, DEFAULT_PASSWORD, "First User"), 201)

    response = auth_client.register(username, DEFAULT_PASSWORD, "Second User")

    assert_error(response, 409, "USERNAME_ALREADY_EXISTS")


def test_wrong_password_is_rejected(
    auth_client: AuthClient,
    authenticated_user: dict,
):
    response = auth_client.login(authenticated_user["username"], "WrongPass99")

    assert_error(response, 401, "INVALID_CREDENTIALS")


@pytest.mark.parametrize("username", ["abc", "bad-name", "中文用户"])
def test_invalid_username_is_rejected(auth_client: AuthClient, username: str):
    response = auth_client.register(username, DEFAULT_PASSWORD, "Invalid User")

    assert_error(response, 400, "INVALID_REQUEST")


def test_short_password_is_rejected(auth_client: AuthClient):
    response = auth_client.register(unique_username("short"), "Pass123", "Invalid User")

    assert_error(response, 400, "INVALID_REQUEST")
