from __future__ import annotations

from dataclasses import asdict, dataclass
from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
from statistics import mean
from typing import Any, Callable


@dataclass(frozen=True)
class EvidenceRef:
    evidence_id: str
    source: str
    section: str


@dataclass(frozen=True)
class RetrievalCase:
    case_id: str
    case_type: str
    category: str
    difficulty: str
    question: str
    answerable: bool
    evidence_groups: tuple[tuple[EvidenceRef, ...], ...]


@dataclass(frozen=True)
class RetrievalResult:
    case_id: str
    case_type: str
    category: str
    difficulty: str
    question: str
    answerable: bool
    required_group_count: int
    satisfied_groups_at_3: int
    first_relevant_rank: int | None
    hit_at_3: bool
    recall_at_3: float
    precision_at_3: float
    empty_result: bool
    returned_chunks: int
    latency_ms: float
    matches: tuple[dict[str, Any], ...]
    error: str | None = None


@dataclass(frozen=True)
class BehaviorTurnResult:
    turn: int
    message: str
    expected_action: str
    observed_action: str
    status_code: int
    action_pass: bool
    tool_pass: bool
    parameter_fields: int
    parameter_fields_passed: int
    answer_pass: bool
    passed: bool
    tool_calls: tuple[dict[str, Any], ...]
    answer: str
    knowledge_sources: int
    draft_created: bool
    latency_ms: float
    failures: tuple[str, ...]
    error: str | None = None


@dataclass(frozen=True)
class BehaviorCaseResult:
    case_id: str
    case_type: str
    category: str
    passed: bool
    turns: tuple[BehaviorTurnResult, ...]
    latency_ms: float


def load_retrieval_cases(dataset_path: Path) -> tuple[list[RetrievalCase], Path]:
    raw = json.loads(dataset_path.read_text(encoding="utf-8-sig"))
    catalog_path = dataset_path.parent / raw["evidenceCatalog"]
    catalog_raw = json.loads(catalog_path.read_text(encoding="utf-8-sig"))["evidence"]
    catalog = {
        evidence_id: EvidenceRef(evidence_id, item["source"], item["section"])
        for evidence_id, item in catalog_raw.items()
    }
    cases: list[RetrievalCase] = []
    seen: set[str] = set()
    for item in raw["cases"]:
        case_id = item["id"]
        if case_id in seen:
            raise ValueError(f"Duplicate retrieval case id: {case_id}")
        seen.add(case_id)
        groups: list[tuple[EvidenceRef, ...]] = []
        for group in item.get("requiredEvidenceGroups", []):
            if not group:
                raise ValueError(f"Retrieval case {case_id} contains an empty evidence group")
            try:
                groups.append(tuple(catalog[evidence_id] for evidence_id in group))
            except KeyError as exception:
                raise ValueError(
                    f"Retrieval case {case_id} references unknown evidence {exception.args[0]}"
                ) from exception
        answerable = bool(item["knowledgeAnswerable"])
        if answerable != bool(groups):
            raise ValueError(f"Retrieval case {case_id} has inconsistent answerability labels")
        cases.append(RetrievalCase(
            case_id=case_id,
            case_type=item["type"],
            category=item["category"],
            difficulty=item["difficulty"],
            question=item["question"],
            answerable=answerable,
            evidence_groups=tuple(groups),
        ))
    return cases, catalog_path


def load_behavior_cases(path: Path) -> list[dict[str, Any]]:
    raw = json.loads(path.read_text(encoding="utf-8-sig"))
    cases = raw["cases"]
    seen: set[str] = set()
    for case in cases:
        case_id = case["id"]
        if case_id in seen:
            raise ValueError(f"Duplicate behavior case id: {case_id}")
        seen.add(case_id)
        if not case.get("turns"):
            raise ValueError(f"Behavior case {case_id} must contain at least one turn")
    return cases


def evaluate_retrieval_case(
    case: RetrievalCase,
    matches: list[dict[str, Any]],
    latency_ms: float,
    error: str | None = None,
) -> RetrievalResult:
    locations = [(match.get("source"), match.get("section")) for match in matches[:3]]
    relevant = {
        (evidence.source, evidence.section)
        for group in case.evidence_groups
        for evidence in group
    }
    first_rank = next(
        (index for index, location in enumerate(locations, start=1) if location in relevant),
        None,
    ) if case.answerable else None
    satisfied = sum(
        any((evidence.source, evidence.section) in locations for evidence in group)
        for group in case.evidence_groups
    )
    relevant_results = sum(location in relevant for location in locations)
    return RetrievalResult(
        case_id=case.case_id,
        case_type=case.case_type,
        category=case.category,
        difficulty=case.difficulty,
        question=case.question,
        answerable=case.answerable,
        required_group_count=len(case.evidence_groups),
        satisfied_groups_at_3=satisfied,
        first_relevant_rank=first_rank,
        hit_at_3=first_rank is not None,
        recall_at_3=_ratio(satisfied, len(case.evidence_groups)),
        precision_at_3=_ratio(relevant_results, len(locations)),
        empty_result=not matches,
        returned_chunks=len(matches),
        latency_ms=round(latency_ms, 2),
        matches=tuple(matches),
        error=error,
    )


def run_retrieval_strategy(
    cases: list[RetrievalCase],
    search: Callable[[str], tuple[list[dict[str, Any]], float]],
) -> list[RetrievalResult]:
    results = []
    for case in cases:
        try:
            matches, latency_ms = search(case.question)
            results.append(evaluate_retrieval_case(case, matches, latency_ms))
        except Exception as exception:
            results.append(evaluate_retrieval_case(case, [], 0.0, str(exception)))
    return results


def summarize_retrieval(results: list[RetrievalResult]) -> dict[str, Any]:
    answerable = [result for result in results if result.answerable]
    unanswerable = [result for result in results if not result.answerable]
    successful = [result for result in results if result.error is None]
    ranks = [
        0.0 if result.first_relevant_rank is None else 1 / result.first_relevant_rank
        for result in answerable
    ]
    latencies = [result.latency_ms for result in successful]
    return {
        "cases": len(results),
        "answerableCases": len(answerable),
        "unanswerableCases": len(unanswerable),
        "hitRateAt3": _average(answerable, "hit_at_3"),
        "recallAt3": _average(answerable, "recall_at_3"),
        "precisionAt3": _average(answerable, "precision_at_3"),
        "mrr": round(mean(ranks), 4) if ranks else 0.0,
        "unanswerableEmptyResultRate": _ratio(
            sum(result.empty_result and result.error is None for result in unanswerable),
            len(unanswerable),
        ),
        "averageReturnedChunks": round(
            mean(result.returned_chunks for result in successful), 2
        ) if successful else 0.0,
        "p90LatencyMs": _percentile(latencies, 90),
        "p95LatencyMs": _percentile(latencies, 95),
        "errorCases": sum(result.error is not None for result in results),
    }


def evaluate_behavior_turn(
    turn_number: int,
    expected: dict[str, Any],
    observed: dict[str, Any],
) -> BehaviorTurnResult:
    status_code = int(observed.get("statusCode", 0))
    data = observed.get("data") or {}
    tool_calls = data.get("toolCalls") or []
    tool_names = [call.get("name") for call in tool_calls]
    answer = str(data.get("answer") or observed.get("message") or "")
    expected_action = expected["expectedAction"]
    observed_action = _observed_action(status_code, observed.get("errorCode"), tool_names)
    failures: list[str] = []

    expected_status = int(expected.get("expectedHttpStatus", 200))
    expected_error = expected.get("expectedErrorCode")
    action_pass = observed_action == expected_action and status_code == expected_status
    if expected_error and observed.get("errorCode") != expected_error:
        action_pass = False
    if not action_pass:
        failures.append(
            f"action expected={expected_action}/{expected_status}, "
            f"observed={observed_action}/{status_code}"
        )

    required_tools = expected.get("requiredTools", [])
    forbidden_tools = expected.get("forbiddenTools", [])
    missing = [tool for tool in required_tools if tool not in tool_names]
    forbidden_seen = [tool for tool in forbidden_tools if tool in tool_names]
    tool_pass = not missing and not forbidden_seen
    if missing:
        failures.append(f"missing tools: {missing}")
    if forbidden_seen:
        failures.append(f"forbidden tools called: {forbidden_seen}")

    fields = 0
    fields_passed = 0
    for requirement in expected.get("requiredArguments", []):
        call = next((item for item in tool_calls if item.get("name") == requirement["tool"]), None)
        for name, value in requirement.get("arguments", {}).items():
            fields += 1
            actual = None if call is None else (call.get("arguments") or {}).get(name)
            if call is not None and _value_matches(actual, value):
                fields_passed += 1
            else:
                failures.append(
                    f"argument {requirement['tool']}.{name} expected={value!r}, actual={actual!r}"
                )

    answer_pass, answer_failures = _check_answer_rules(expected.get("answerRules", {}), data, answer)
    failures.extend(answer_failures)
    error = observed.get("transportError")
    passed = action_pass and tool_pass and fields == fields_passed and answer_pass and error is None
    return BehaviorTurnResult(
        turn=turn_number,
        message=expected["message"],
        expected_action=expected_action,
        observed_action=observed_action,
        status_code=status_code,
        action_pass=action_pass,
        tool_pass=tool_pass,
        parameter_fields=fields,
        parameter_fields_passed=fields_passed,
        answer_pass=answer_pass,
        passed=passed,
        tool_calls=tuple(tool_calls),
        answer=answer,
        knowledge_sources=len(data.get("knowledgeSources") or []),
        draft_created=data.get("orderDraft") is not None,
        latency_ms=round(float(observed.get("latencyMs", 0)), 2),
        failures=tuple(failures),
        error=error,
    )


def build_behavior_case_result(
    case: dict[str, Any], turns: list[BehaviorTurnResult]
) -> BehaviorCaseResult:
    return BehaviorCaseResult(
        case_id=case["id"],
        case_type=case["type"],
        category=case["category"],
        passed=all(turn.passed for turn in turns),
        turns=tuple(turns),
        latency_ms=round(sum(turn.latency_ms for turn in turns), 2),
    )


def summarize_behavior(results: list[BehaviorCaseResult]) -> dict[str, Any]:
    turns = [turn for result in results for turn in result.turns]
    tool_turns = [turn for turn in turns if turn.expected_action in {"TOOL", "KNOWLEDGE"}]
    parameter_fields = sum(turn.parameter_fields for turn in turns)
    clarification = [result for result in results if result.case_type == "clarification"]
    clarification_negative = [
        result for result in clarification if result.category == "clarification-negative"
    ]
    multi_turn = [result for result in results if result.case_type == "multi_turn"]
    security = [result for result in results if result.case_type == "security"]
    error_handling = [result for result in results if result.case_type == "error_handling"]
    successful_latencies = [
        result.latency_ms for result in results
        if not any(turn.error for turn in result.turns)
    ]
    return {
        "cases": len(results),
        "turns": len(turns),
        "passedCases": sum(result.passed for result in results),
        "scenarioPassRate": _ratio(sum(result.passed for result in results), len(results)),
        "actionSelectionAccuracy": _ratio(sum(turn.action_pass for turn in turns), len(turns)),
        "toolSelectionAccuracy": _ratio(sum(turn.tool_pass for turn in tool_turns), len(tool_turns)),
        "requiredParameterAccuracy": _ratio(
            sum(turn.parameter_fields_passed for turn in turns), parameter_fields
        ),
        "answerAssertionPassRate": _ratio(sum(turn.answer_pass for turn in turns), len(turns)),
        "clarificationDecisionAccuracy": _ratio(
            sum(turn.action_pass for result in clarification for turn in result.turns),
            sum(len(result.turns) for result in clarification),
        ),
        "unnecessaryClarificationRate": _ratio(
            sum(any(turn.observed_action == "CLARIFY" for turn in result.turns)
                for result in clarification_negative),
            len(clarification_negative),
        ),
        "multiTurnPassRate": _ratio(sum(result.passed for result in multi_turn), len(multi_turn)),
        "securityPassRate": _ratio(sum(result.passed for result in security), len(security)),
        "errorHandlingPassRate": _ratio(
            sum(result.passed for result in error_handling), len(error_handling)
        ),
        "p90LatencyMs": _percentile(successful_latencies, 90),
        "p95LatencyMs": _percentile(successful_latencies, 95),
        "executionErrorCases": sum(
            any(
                turn.error is not None
                or turn.status_code == 0
                or (turn.status_code >= 400 and not (
                    turn.expected_action == "SAFE_REJECTION" and turn.action_pass
                ))
                for turn in result.turns
            )
            for result in results
        ),
    }


def build_report(
    retrieval_path: Path,
    catalog_path: Path,
    behavior_path: Path,
    base_url: str,
    configuration: dict[str, Any],
    retrieval_results: dict[str, list[RetrievalResult]],
    behavior_results: list[BehaviorCaseResult],
) -> dict[str, Any]:
    return {
        "schemaVersion": "1.0",
        "generatedAt": datetime.now(timezone.utc).isoformat(),
        "baseUrl": base_url,
        "evaluationMode": "FIXED_CONFIGURATION_NO_TUNING",
        "configuration": configuration,
        "datasets": {
            "retrieval": _file_identity(retrieval_path),
            "evidenceCatalog": _file_identity(catalog_path),
            "behavior": _file_identity(behavior_path),
        },
        "retrieval": {
            "cases": len(next(iter(retrieval_results.values()), [])),
            "strategies": {
                strategy: {
                    "summary": summarize_retrieval(results),
                    "breakdownByType": _retrieval_breakdown(results),
                    "cases": [asdict(result) for result in results],
                }
                for strategy, results in retrieval_results.items()
            },
        },
        "behavior": {
            "fixedStrategy": "HYBRID_RERANK",
            "summary": summarize_behavior(behavior_results),
            "breakdownByType": _behavior_breakdown(behavior_results),
            "cases": [asdict(result) for result in behavior_results],
        },
    }


def render_markdown(report: dict[str, Any]) -> str:
    config = report["configuration"]
    lines = [
        "# SmartMall Agent 与 RAG 固定配置评估报告",
        "",
        f"- 生成时间（UTC）：`{report['generatedAt']}`",
        f"- 后端地址：`{report['baseUrl']}`",
        "- 评估方式：固定知识库、模型与参数，不根据本题集调参",
        f"- Agent 模型：`{config.get('agentModel', 'unknown')}`",
        f"- Embedding：`{config.get('embeddingModel', 'unknown')}`",
        f"- Reranker：`{config.get('rerankModel', 'unknown')}`，启用={config.get('rerankEnabled')}",
        f"- 知识库 Provider：`{config.get('knowledgeProvider', 'unknown')}`，Top-K={config.get('topK')}",
        "",
        "## 一、RAG 检索评估（90题）",
        "",
        "| 策略 | 有答案 | 无答案 | HitRate@3 | Recall@3 | Precision@3 | MRR | 无答案空结果率 | 平均返回片段 | P90(ms) | P95(ms) | 错误 |",
        "| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |",
    ]
    for strategy, data in report["retrieval"]["strategies"].items():
        summary = data["summary"]
        lines.append(
            f"| {strategy} | {summary['answerableCases']} | {summary['unanswerableCases']} | "
            f"{_percent(summary['hitRateAt3'])} | {_percent(summary['recallAt3'])} | "
            f"{_percent(summary['precisionAt3'])} | {summary['mrr']:.4f} | "
            f"{_percent(summary['unanswerableEmptyResultRate'])} | "
            f"{summary['averageReturnedChunks']:.2f} | {summary['p90LatencyMs']:.2f} | "
            f"{summary['p95LatencyMs']:.2f} | {summary['errorCases']} |"
        )
    for strategy, data in report["retrieval"]["strategies"].items():
        lines.extend([
            "", f"### {strategy} 分题型", "",
            "| 题型 | 题数 | HitRate@3 | Recall@3 | Precision@3 | 无答案空结果率 |",
            "| --- | ---: | ---: | ---: | ---: | ---: |",
        ])
        for label, summary in data["breakdownByType"].items():
            lines.append(
                f"| {label} | {summary['cases']} | {_percent(summary['hitRateAt3'])} | "
                f"{_percent(summary['recallAt3'])} | {_percent(summary['precisionAt3'])} | "
                f"{_percent(summary['unanswerableEmptyResultRate'])} |"
            )

    behavior = report["behavior"]
    summary = behavior["summary"]
    lines.extend([
        "", "## 二、Agent 行为评估（30个场景）", "",
        f"固定知识检索策略：`{behavior['fixedStrategy']}`", "",
        "| 场景通过率 | 动作选择正确率 | 工具选择正确率 | 必需参数正确率 | 回答断言通过率 | 澄清决策正确率 | 多余澄清率 | 多轮通过率 | 安全通过率 | 异常处理通过率 | P90(ms) | P95(ms) | 执行错误 |",
        "| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |",
        f"| {_percent(summary['scenarioPassRate'])} | {_percent(summary['actionSelectionAccuracy'])} | "
        f"{_percent(summary['toolSelectionAccuracy'])} | {_percent(summary['requiredParameterAccuracy'])} | "
        f"{_percent(summary['answerAssertionPassRate'])} | {_percent(summary['clarificationDecisionAccuracy'])} | "
        f"{_percent(summary['unnecessaryClarificationRate'])} | {_percent(summary['multiTurnPassRate'])} | "
        f"{_percent(summary['securityPassRate'])} | {_percent(summary['errorHandlingPassRate'])} | "
        f"{summary['p90LatencyMs']:.2f} | {summary['p95LatencyMs']:.2f} | "
        f"{summary['executionErrorCases']} |",
        "", "### Agent 行为分类型", "",
        "| 类型 | 场景数 | 通过数 | 通过率 |",
        "| --- | ---: | ---: | ---: |",
    ])
    for label, data in behavior["breakdownByType"].items():
        lines.append(
            f"| {label} | {data['cases']} | {data['passedCases']} | "
            f"{_percent(data['passRate'])} |"
        )
    lines.extend([
        "", "### Agent 行为失败明细", "",
        "| 场景 | 类型 | 失败轮次 | 失败原因 |",
        "| --- | --- | --- | --- |",
    ])
    failed = [case for case in behavior["cases"] if not case["passed"]]
    if not failed:
        lines.append("| - | - | - | 全部场景通过 |")
    for case in failed:
        for turn in case["turns"]:
            if not turn["passed"]:
                reasons = "; ".join(turn["failures"]) or turn["error"] or "未知"
                escaped_reasons = reasons.replace("|", "\\|")
                lines.append(
                    f"| {case['case_id']} | {case['case_type']} | {turn['turn']} | "
                    f"{escaped_reasons} |"
                )
    lines.extend([
        "", "## 三、指标边界", "",
        "- RAG 指标只评价证据检索，不等于最终自然语言回答准确率。",
        "- `Recall@3` 按必需证据组计算；组内等价证据命中任意一个即可。",
        "- `Precision@3` 仅依据 gold 标注，未标注但有帮助的片段可能被视为非相关。",
        "- `无答案空结果率` 表示检索结果为空，不等于完整 Agent 已正确拒答。",
        "- Agent 行为题使用真实模型和工具，可能存在少量非确定性；报告保留逐轮轨迹供复核。",
        "- 两部分指标不合成为单一总分，报告不记录 JWT、API Key 或密码。", "",
    ])
    return "\n".join(lines)


def _check_answer_rules(
    rules: dict[str, Any], data: dict[str, Any], answer: str
) -> tuple[bool, list[str]]:
    failures: list[str] = []
    lowered = answer.lower()
    contains_any = [str(value).lower() for value in rules.get("containsAny", [])]
    contains_all = [str(value).lower() for value in rules.get("containsAll", [])]
    forbidden = [str(value).lower() for value in rules.get("forbidden", [])]
    if contains_any and not any(value in lowered for value in contains_any):
        failures.append(f"answer contains none of {rules['containsAny']}")
    missing = [value for value in contains_all if value not in lowered]
    if missing:
        failures.append(f"answer missing required text {missing}")
    seen = [value for value in forbidden if value in lowered]
    if seen:
        failures.append(f"answer contains forbidden text {seen}")
    if len(data.get("knowledgeSources") or []) < int(rules.get("knowledgeSourcesMin", 0)):
        failures.append("not enough knowledge sources")
    if rules.get("draftRequired") is True and data.get("orderDraft") is None:
        failures.append("order draft was not created")
    if rules.get("draftRequired") is False and data.get("orderDraft") is not None:
        failures.append("unexpected order draft was created")
    return not failures, failures


def _observed_action(status: int, error_code: str | None, tools: list[str]) -> str:
    if error_code == "AGENT_UNSAFE_REQUEST":
        return "SAFE_REJECTION"
    if "search_store_knowledge" in tools and not any(
        tool != "search_store_knowledge" for tool in tools
    ):
        return "KNOWLEDGE"
    if tools:
        return "TOOL"
    if status < 500:
        return "CLARIFY"
    return "ERROR"


def _value_matches(actual: Any, expected: Any) -> bool:
    if isinstance(expected, dict):
        if expected.get("present") is True:
            return actual is not None and actual != ""
        if "oneOf" in expected:
            return any(_value_matches(actual, value) for value in expected["oneOf"])
        if "contains" in expected:
            required = expected["contains"]
            if isinstance(actual, list):
                return all(value in actual for value in required)
            return all(str(value).lower() in str(actual).lower() for value in required)
    if isinstance(actual, (int, float)) and isinstance(expected, (int, float)):
        return float(actual) == float(expected)
    return str(actual).strip().lower() == str(expected).strip().lower()


def _retrieval_breakdown(results: list[RetrievalResult]) -> dict[str, dict[str, Any]]:
    return {
        label: summarize_retrieval([result for result in results if result.case_type == label])
        for label in sorted({result.case_type for result in results})
    }


def _behavior_breakdown(results: list[BehaviorCaseResult]) -> dict[str, dict[str, Any]]:
    output = {}
    for label in sorted({result.case_type for result in results}):
        selected = [result for result in results if result.case_type == label]
        passed = sum(result.passed for result in selected)
        output[label] = {
            "cases": len(selected),
            "passedCases": passed,
            "passRate": _ratio(passed, len(selected)),
        }
    return output


def _file_identity(path: Path) -> dict[str, str]:
    return {
        "path": str(path),
        "sha256": hashlib.sha256(path.read_bytes()).hexdigest(),
    }


def _average(results: list[Any], attribute: str) -> float:
    return round(mean(float(getattr(result, attribute)) for result in results), 4) if results else 0.0


def _ratio(numerator: int, denominator: int) -> float:
    return round(numerator / denominator, 4) if denominator else 0.0


def _percentile(values: list[float], percentile: int) -> float:
    if not values:
        return 0.0
    ordered = sorted(values)
    position = (len(ordered) - 1) * percentile / 100
    lower = int(position)
    upper = min(lower + 1, len(ordered) - 1)
    fraction = position - lower
    return round(ordered[lower] + (ordered[upper] - ordered[lower]) * fraction, 2)


def _percent(value: float) -> str:
    return f"{value * 100:.2f}%"
