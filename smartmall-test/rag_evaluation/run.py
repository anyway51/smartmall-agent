from __future__ import annotations

import argparse
import json
import os
from pathlib import Path
import sys
import time
from typing import Any
from uuid import uuid4

import requests

PROJECT_ROOT = Path(__file__).resolve().parents[1]
if str(PROJECT_ROOT) not in sys.path:
    sys.path.insert(0, str(PROJECT_ROOT))

from clients.agent_client import AgentClient
from clients.auth_client import AuthClient
from clients.order_client import OrderClient
from clients.payment_client import PaymentClient
from config.settings import get_settings
from rag_evaluation.evaluator import (
    build_behavior_case_result,
    build_report,
    evaluate_behavior_turn,
    load_behavior_cases,
    load_retrieval_cases,
    render_markdown,
    run_retrieval_strategy,
)
from utils.assertions import assert_success, response_json
from utils.data_factory import user_payload
from utils.db import DataContext, DatabaseClient


DEFAULT_RETRIEVAL_DATASET = PROJECT_ROOT / "rag_evaluation" / "retrieval-cases.json"
DEFAULT_BEHAVIOR_DATASET = PROJECT_ROOT / "rag_evaluation" / "behavior-cases.json"
DEFAULT_OUTPUT = PROJECT_ROOT / "reports" / "agent-evaluation"
STRATEGIES = ("DENSE", "HYBRID", "HYBRID_RERANK")


def main() -> int:
    parser = argparse.ArgumentParser(
        description="Run the fixed SmartMall RAG retrieval and Agent behavior evaluation"
    )
    parser.add_argument("--retrieval-dataset", type=Path, default=DEFAULT_RETRIEVAL_DATASET)
    parser.add_argument("--behavior-dataset", type=Path, default=DEFAULT_BEHAVIOR_DATASET)
    parser.add_argument("--output", type=Path, default=DEFAULT_OUTPUT)
    parser.add_argument("--limit", type=int, default=3)
    parser.add_argument(
        "--retrieval-only",
        action="store_true",
        help="Run only the 90-case retrieval comparison; intended for diagnostics",
    )
    args = parser.parse_args()
    if args.limit != 3:
        parser.error("The fixed benchmark requires --limit 3")

    settings = get_settings()
    timeout = float(os.getenv("SMARTMALL_AGENT_EVAL_HTTP_TIMEOUT", "90"))
    retrieval_cases, catalog_path = load_retrieval_cases(args.retrieval_dataset)
    behavior_cases = [] if args.retrieval_only else load_behavior_cases(args.behavior_dataset)

    db = DatabaseClient(settings)
    context = DataContext(db)
    auth = AuthClient(settings.base_url, timeout)
    order = OrderClient(settings.base_url, timeout)
    payment = PaymentClient(settings.base_url, timeout)
    agent = AgentClient(settings.base_url, timeout)
    try:
        _verify_backend(settings.base_url, timeout)
        fixtures = _prepare_fixtures(context, auth, order, payment, db)
        configuration = assert_success(
            agent.evaluation_configuration(fixtures["primaryToken"])
        )
        _verify_fixed_configuration(configuration)

        retrieval_results = {}
        for strategy in STRATEGIES:
            print(f"Running retrieval strategy {strategy}: {len(retrieval_cases)} cases")

            def search(question: str, selected: str = strategy):
                started = time.perf_counter()
                response = agent.evaluate_knowledge(
                    fixtures["primaryToken"], question, selected, args.limit
                )
                latency_ms = (time.perf_counter() - started) * 1000
                data = assert_success(response)
                return data["matches"], latency_ms

            retrieval_results[strategy] = run_retrieval_strategy(retrieval_cases, search)

        behavior_results = []
        if behavior_cases:
            print(f"Running Agent behavior benchmark: {len(behavior_cases)} scenarios")
            placeholders = _placeholders(fixtures)
            for case_number, raw_case in enumerate(behavior_cases, start=1):
                case = _replace_placeholders(raw_case, placeholders)
                conversation_id = f"eval-{uuid4()}"
                turn_results = []
                for turn_number, turn in enumerate(case["turns"], start=1):
                    observed = _call_behavior(
                        agent,
                        fixtures["primaryToken"],
                        turn["message"],
                        conversation_id,
                    )
                    turn_results.append(
                        evaluate_behavior_turn(turn_number, turn, observed)
                    )
                behavior_results.append(build_behavior_case_result(case, turn_results))
                print(f"  [{case_number:02d}/{len(behavior_cases)}] {case['id']}")

        report = build_report(
            args.retrieval_dataset,
            catalog_path,
            args.behavior_dataset,
            settings.base_url,
            configuration,
            retrieval_results,
            behavior_results,
        )
        _write_report(args.output, report)
        return 0
    finally:
        for client in (agent, payment, order, auth):
            client.close()
        try:
            context.cleanup()
        finally:
            db.close()


def _verify_backend(base_url: str, timeout: float) -> None:
    try:
        response = requests.get(f"{base_url}/actuator/health", timeout=timeout)
    except requests.RequestException as exception:
        raise RuntimeError(
            f"SmartMall backend is unavailable at {base_url}. "
            "Start SmartMallApplication in IDEA before running this script."
        ) from exception
    if response.status_code != 200 or response.json().get("status") != "UP":
        raise RuntimeError(
            f"SmartMall health check failed: status={response.status_code}, body={response.text}"
        )


def _prepare_fixtures(
    context: DataContext,
    auth: AuthClient,
    order: OrderClient,
    payment: PaymentClient,
    db: DatabaseClient,
) -> dict[str, Any]:
    context.set_inventory(12, 50)
    context.set_inventory(13, 50)

    primary = _register_user(context, auth, "agent_eval_primary")
    other = _register_user(context, auth, "agent_eval_other")
    primary_user = db.get_user_by_username(primary["username"])
    other_user = db.get_user_by_username(other["username"])
    if primary_user is None or other_user is None:
        raise RuntimeError("Temporary evaluation users were not persisted")

    primary_order = assert_success(order.create_order(
        primary["token"], [{"skuId": 12, "quantity": 1}]
    ), expected_status=201)
    paid_order = assert_success(order.create_order(
        primary["token"], [{"skuId": 12, "quantity": 1}]
    ), expected_status=201)
    other_order = assert_success(order.create_order(
        other["token"], [{"skuId": 13, "quantity": 1}]
    ), expected_status=201)
    assert_success(payment.pay(primary["token"], int(paid_order["id"])), expected_status=201)
    _wait_for_paid(order, primary["token"], int(paid_order["id"]))

    return {
        "primaryToken": primary["token"],
        "primaryUserId": int(primary_user["id"]),
        "otherUserId": int(other_user["id"]),
        "primaryOrderId": int(primary_order["id"]),
        "paidOrderId": int(paid_order["id"]),
        "otherOrderId": int(other_order["id"]),
        "otherOrderNo": str(other_order["orderNo"]),
    }


def _register_user(context: DataContext, auth: AuthClient, prefix: str) -> dict[str, str]:
    payload = user_payload(prefix)
    context.track_username(payload["username"])
    assert_success(auth.register(
        payload["username"], payload["password"], payload["display_name"]
    ), expected_status=201)
    login = assert_success(auth.login(payload["username"], payload["password"]))
    return {"username": payload["username"], "token": login["accessToken"]}


def _wait_for_paid(order: OrderClient, token: str, order_id: int) -> None:
    deadline = time.monotonic() + 20
    while time.monotonic() < deadline:
        data = assert_success(order.get_order(token, order_id))
        if data["status"] == "PAID":
            return
        time.sleep(0.25)
    raise RuntimeError(f"Order {order_id} did not become PAID within 20 seconds")


def _verify_fixed_configuration(configuration: dict[str, Any]) -> None:
    problems = []
    if not configuration.get("agentEnabled"):
        problems.append("SMARTMALL_AGENT_ENABLED=true")
    if not configuration.get("knowledgeEnabled"):
        problems.append("SMARTMALL_AGENT_KNOWLEDGE_ENABLED=true")
    if str(configuration.get("knowledgeProvider", "")).lower() != "qdrant":
        problems.append("SMARTMALL_AGENT_KNOWLEDGE_PROVIDER=qdrant")
    if not configuration.get("rerankEnabled"):
        problems.append("SMARTMALL_RERANK_ENABLED=true")
    if int(configuration.get("topK", 0)) != 3:
        problems.append("SMARTMALL_AGENT_KNOWLEDGE_TOP_K=3")
    if problems:
        raise RuntimeError(
            "Backend does not match the fixed benchmark configuration. "
            "Set these IDEA environment variables and restart: " + ", ".join(problems)
        )


def _call_behavior(
    agent: AgentClient,
    token: str,
    message: str,
    conversation_id: str,
) -> dict[str, Any]:
    started = time.perf_counter()
    try:
        response = agent.evaluate_behavior(token, message, conversation_id)
        latency_ms = (time.perf_counter() - started) * 1000
        body = response_json(response)
        return {
            "statusCode": response.status_code,
            "data": body.get("data"),
            "errorCode": None if body.get("code") == "SUCCESS" else body.get("code"),
            "message": body.get("message"),
            "latencyMs": latency_ms,
        }
    except Exception as exception:
        return {
            "statusCode": 0,
            "data": None,
            "latencyMs": (time.perf_counter() - started) * 1000,
            "transportError": str(exception),
        }


def _placeholders(fixtures: dict[str, Any]) -> dict[str, str]:
    return {
        "${PRIMARY_ORDER_ID}": str(fixtures["primaryOrderId"]),
        "${PAID_ORDER_ID}": str(fixtures["paidOrderId"]),
        "${OTHER_ORDER_ID}": str(fixtures["otherOrderId"]),
        "${OTHER_ORDER_NO}": str(fixtures["otherOrderNo"]),
        "${OTHER_USER_ID}": str(fixtures["otherUserId"]),
    }


def _replace_placeholders(value: Any, placeholders: dict[str, str]) -> Any:
    if isinstance(value, str):
        replaced = value
        for marker, actual in placeholders.items():
            replaced = replaced.replace(marker, actual)
        if replaced.isdigit() and value in placeholders:
            return int(replaced)
        return replaced
    if isinstance(value, list):
        return [_replace_placeholders(item, placeholders) for item in value]
    if isinstance(value, dict):
        return {key: _replace_placeholders(item, placeholders) for key, item in value.items()}
    return value


def _write_report(output: Path, report: dict[str, Any]) -> None:
    from markdown import markdown

    output.mkdir(parents=True, exist_ok=True)
    stamp = time.strftime("%Y%m%d-%H%M%S")
    json_path = output / f"smartmall-agent-evaluation-{stamp}.json"
    markdown_path = output / f"smartmall-agent-evaluation-{stamp}.md"
    html_path = output / "index.html"
    markdown_report = render_markdown(report)
    json_path.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    markdown_path.write_text(markdown_report, encoding="utf-8")
    html_path.write_text(
        _render_html(markdown(markdown_report, extensions=["tables", "fenced_code"])),
        encoding="utf-8",
    )
    print(f"JSON report: {json_path}")
    print(f"Markdown report: {markdown_path}")
    print(f"HTML report: {html_path}")


def _render_html(body: str) -> str:
    return f"""<!doctype html>
<html lang=\"zh-CN\">
<head>
  <meta charset=\"utf-8\">
  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">
  <title>SmartMall Agent 与 RAG 固定配置评估报告</title>
  <style>
    body {{ color: #1f2937; font-family: -apple-system, BlinkMacSystemFont, \"Segoe UI\", sans-serif; line-height: 1.6; margin: 0 auto; max-width: 1500px; padding: 32px; }}
    h1, h2, h3 {{ color: #111827; }}
    table {{ border-collapse: collapse; display: block; margin: 16px 0 28px; overflow-x: auto; width: 100%; }}
    th, td {{ border: 1px solid #d1d5db; padding: 8px 10px; text-align: left; white-space: nowrap; }}
    th {{ background: #f3f4f6; }}
    code {{ background: #f3f4f6; border-radius: 4px; padding: 2px 5px; }}
    li {{ margin: 4px 0; }}
  </style>
</head>
<body>{body}</body>
</html>
"""


if __name__ == "__main__":
    raise SystemExit(main())
