from datetime import datetime
import uuid


DEFAULT_PASSWORD = "Password123"


def unique_username(prefix: str = "auto") -> str:
    timestamp = datetime.now().strftime("%m%d%H%M%S")
    suffix = uuid.uuid4().hex[:6]
    return f"{prefix}_{timestamp}_{suffix}"[:30]


def user_payload(prefix: str = "auto") -> dict[str, str]:
    return {
        "username": unique_username(prefix),
        "password": DEFAULT_PASSWORD,
        "display_name": "Automation User",
    }
