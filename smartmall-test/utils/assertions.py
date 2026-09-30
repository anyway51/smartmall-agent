from requests import Response


def response_json(response: Response) -> dict:
    try:
        return response.json()
    except ValueError as exception:
        raise AssertionError(
            f"Expected a JSON response, got status={response.status_code}, body={response.text!r}"
        ) from exception


def assert_success(response: Response, expected_status: int = 200):
    assert response.status_code == expected_status, response.text
    body = response_json(response)
    assert body["code"] == "SUCCESS"
    assert body["message"] == "OK"
    return body["data"]


def assert_error(response: Response, expected_status: int, expected_code: str):
    assert response.status_code == expected_status, response.text
    body = response_json(response)
    assert body["code"] == expected_code
    assert body["data"] is None or isinstance(body["data"], dict)
    return body
