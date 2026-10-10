from collections.abc import Iterable
from dataclasses import dataclass, field
from datetime import datetime
from typing import Any

import pymysql
from pymysql.cursors import DictCursor

from config.settings import Settings


class DatabaseClient:
    def __init__(self, settings: Settings):
        self.connection = pymysql.connect(
            host=settings.db_host,
            port=settings.db_port,
            user=settings.db_username,
            password=settings.db_password,
            database=settings.db_name,
            charset="utf8mb4",
            cursorclass=DictCursor,
            autocommit=True,
        )

    def close(self) -> None:
        self.connection.close()

    def _ensure_connection(self) -> None:
        self.connection.ping()

    def fetch_one(self, sql: str, params: tuple | list | None = None) -> dict | None:
        self._ensure_connection()
        with self.connection.cursor() as cursor:
            cursor.execute(sql, params)
            return cursor.fetchone()

    def fetch_all(self, sql: str, params: tuple | list | None = None) -> list[dict]:
        self._ensure_connection()
        with self.connection.cursor() as cursor:
            cursor.execute(sql, params)
            return list(cursor.fetchall())

    def scalar(self, sql: str, params: tuple | list | None = None) -> Any:
        row = self.fetch_one(sql, params)
        if row is None:
            return None
        return next(iter(row.values()))

    def execute(self, sql: str, params: tuple | list | None = None) -> int:
        self._ensure_connection()
        with self.connection.cursor() as cursor:
            return cursor.execute(sql, params)

    def get_user_by_username(self, username: str) -> dict | None:
        return self.fetch_one(
            "SELECT id, username, password_hash, display_name, status "
            "FROM app_user WHERE username = %s",
            (username,),
        )

    def get_inventory(self, sku_id: int) -> dict | None:
        return self.fetch_one(
            "SELECT sku_id, available_quantity, updated_at FROM inventory WHERE sku_id = %s",
            (sku_id,),
        )

    def get_order_by_no(self, order_no: str) -> dict | None:
        return self.fetch_one(
            "SELECT id, order_no, user_id, status, total_amount "
            "FROM customer_order WHERE order_no = %s",
            (order_no,),
        )

    def get_order_by_idempotency_key(self, user_id: int, idempotency_key: str) -> dict | None:
        return self.fetch_one(
            "SELECT id, order_no, user_id, status, total_amount, idempotency_key, request_hash "
            "FROM customer_order WHERE user_id = %s AND idempotency_key = %s",
            (user_id, idempotency_key),
        )

    def count_orders_by_idempotency_key(self, user_id: int, idempotency_key: str) -> int:
        return int(
            self.scalar(
                "SELECT COUNT(*) FROM customer_order "
                "WHERE user_id = %s AND idempotency_key = %s",
                (user_id, idempotency_key),
            )
        )

    def get_order_items(self, order_id: int) -> list[dict]:
        return self.fetch_all(
            "SELECT sku_id, product_id, unit_price, quantity, line_amount "
            "FROM order_item WHERE order_id = %s ORDER BY id",
            (order_id,),
        )

    def count_inventory_logs(self, order_id: int) -> int:
        return int(self.scalar("SELECT COUNT(*) FROM inventory_log WHERE order_id = %s", (order_id,)))

    def count_status_logs(self, order_id: int) -> int:
        return int(self.scalar("SELECT COUNT(*) FROM order_status_log WHERE order_id = %s", (order_id,)))

    def count_orders_for_user(self, user_id: int) -> int:
        return int(self.scalar("SELECT COUNT(*) FROM customer_order WHERE user_id = %s", (user_id,)))

    def get_payment_by_order_id(self, order_id: int) -> dict | None:
        return self.fetch_one(
            "SELECT id, payment_no, order_id, user_id, status, amount, paid_at "
            "FROM payment WHERE order_id = %s",
            (order_id,),
        )

    def count_payments_for_order(self, order_id: int) -> int:
        return int(self.scalar("SELECT COUNT(*) FROM payment WHERE order_id = %s", (order_id,)))

    def get_consumed_message_for_order(self, order_id: int) -> dict | None:
        return self.fetch_one(
            "SELECT event_id, event_type, payment_id, order_id, consumed_at "
            "FROM consumed_message WHERE order_id = %s",
            (order_id,),
        )

    def count_consumed_messages(self, event_id: str) -> int:
        return int(
            self.scalar(
                "SELECT COUNT(*) FROM consumed_message WHERE event_id = %s",
                (event_id,),
            )
        )

    def get_outbox_by_payment_id(self, payment_id: int) -> dict | None:
        return self.fetch_one(
            "SELECT id, event_id, aggregate_id, event_type, status, attempts, "
            "next_attempt_at, locked_at, locked_by, last_error, sent_at "
            "FROM outbox_event WHERE aggregate_id = %s",
            (payment_id,),
        )

    def cleanup_test_data(
        self,
        usernames: Iterable[str],
        inventory_snapshots: dict[int, "InventorySnapshot"],
    ) -> None:
        usernames = list(set(usernames))
        self._ensure_connection()
        self.connection.begin()
        try:
            with self.connection.cursor() as cursor:
                user_ids: list[int] = []
                if usernames:
                    placeholders = ", ".join(["%s"] * len(usernames))
                    cursor.execute(
                        f"SELECT id FROM app_user WHERE username IN ({placeholders})",
                        usernames,
                    )
                    user_ids = [row["id"] for row in cursor.fetchall()]

                order_ids: list[int] = []
                if user_ids:
                    placeholders = ", ".join(["%s"] * len(user_ids))
                    cursor.execute(
                        f"SELECT id FROM customer_order WHERE user_id IN ({placeholders})",
                        user_ids,
                    )
                    order_ids = [row["id"] for row in cursor.fetchall()]

                if order_ids:
                    placeholders = ", ".join(["%s"] * len(order_ids))
                    cursor.execute(
                        f"DELETE FROM outbox_event WHERE aggregate_id IN "
                        f"(SELECT id FROM payment WHERE order_id IN ({placeholders}))",
                        order_ids,
                    )
                    for table in (
                        "consumed_message",
                        "payment",
                        "inventory_log",
                        "order_status_log",
                        "order_item",
                    ):
                        cursor.execute(
                            f"DELETE FROM {table} WHERE order_id IN ({placeholders})",
                            order_ids,
                        )
                    cursor.execute(
                        f"DELETE FROM customer_order WHERE id IN ({placeholders})",
                        order_ids,
                    )

                if user_ids:
                    placeholders = ", ".join(["%s"] * len(user_ids))
                    cursor.execute(
                        f"DELETE FROM app_user WHERE id IN ({placeholders})",
                        user_ids,
                    )

                for sku_id, snapshot in inventory_snapshots.items():
                    cursor.execute(
                        "UPDATE inventory SET available_quantity = %s, updated_at = %s WHERE sku_id = %s",
                        (snapshot.available_quantity, snapshot.updated_at, sku_id),
                    )
            self.connection.commit()
        except Exception:
            self.connection.rollback()
            raise
        finally:
            self.connection.autocommit(True)


@dataclass(frozen=True)
class InventorySnapshot:
    available_quantity: int
    updated_at: datetime


@dataclass
class DataContext:
    db: DatabaseClient
    usernames: set[str] = field(default_factory=set)
    inventory_snapshots: dict[int, InventorySnapshot] = field(default_factory=dict)

    def track_username(self, username: str) -> None:
        self.usernames.add(username)

    def set_inventory(self, sku_id: int, quantity: int) -> None:
        if sku_id not in self.inventory_snapshots:
            row = self.db.get_inventory(sku_id)
            if row is None:
                raise AssertionError(f"Cannot prepare inventory: SKU {sku_id} has no inventory row")
            self.inventory_snapshots[sku_id] = InventorySnapshot(
                available_quantity=row["available_quantity"],
                updated_at=row["updated_at"],
            )
        self.db.execute(
            "UPDATE inventory SET available_quantity = %s, updated_at = CURRENT_TIMESTAMP(3) WHERE sku_id = %s",
            (quantity, sku_id),
        )

    def cleanup(self) -> None:
        self.db.cleanup_test_data(self.usernames, self.inventory_snapshots)
