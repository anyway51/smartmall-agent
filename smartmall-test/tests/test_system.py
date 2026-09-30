import pytest
import requests

from config.settings import Settings
from utils.assertions import response_json


@pytest.mark.api
def test_system_ping(settings: Settings):
    response = requests.get(
        f"{settings.base_url}/api/v1/system/ping",
        timeout=settings.http_timeout,
    )

    assert response.status_code == 200
    data = response_json(response)
    assert data["status"] == "UP"
    assert data["application"] == "smartmall-backend"
