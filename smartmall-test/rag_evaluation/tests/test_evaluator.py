import tempfile
from pathlib import Path
import unittest

from rag_evaluation.evaluator import (
    EvidenceRef,
    RetrievalCase,
    build_behavior_case_result,
    build_report,
    evaluate_behavior_turn,
    evaluate_retrieval_case,
    render_markdown,
    summarize_behavior,
    summarize_retrieval,
)


class EvaluatorTest(unittest.TestCase):
    def setUp(self):
        self.multi = RetrievalCase(
            "multi", "multi_evidence", "order", "medium", "问题", True,
            ((EvidenceRef("a", "a.md", "A"),),
             (EvidenceRef("b1", "b.md", "B1"), EvidenceRef("b2", "b.md", "B2"))),
        )

    def test_retrieval_metrics_distinguish_hit_recall_and_precision(self):
        result = evaluate_retrieval_case(self.multi, [
            {"source": "a.md", "section": "A"},
            {"source": "noise.md", "section": "Noise"},
            {"source": "b.md", "section": "B2"},
        ], 12)
        self.assertTrue(result.hit_at_3)
        self.assertEqual(1.0, result.recall_at_3)
        self.assertEqual(0.6667, result.precision_at_3)
        self.assertEqual(1, result.first_relevant_rank)

    def test_summary_uses_p90_p95_and_separate_empty_result_rate(self):
        unknown = RetrievalCase(
            "unknown", "unanswerable", "unknown", "hard", "未知", False, ()
        )
        results = [
            evaluate_retrieval_case(self.multi, [{"source": "a.md", "section": "A"}], 10),
            evaluate_retrieval_case(unknown, [], 100),
        ]
        summary = summarize_retrieval(results)
        self.assertEqual(1.0, summary["hitRateAt3"])
        self.assertEqual(0.5, summary["recallAt3"])
        self.assertEqual(1.0, summary["unanswerableEmptyResultRate"])
        self.assertGreater(summary["p95LatencyMs"], summary["p90LatencyMs"])
        self.assertNotIn("p50LatencyMs", summary)

    def test_behavior_checks_tool_action_parameters_and_answer(self):
        expected = {
            "message": "查看商品7", "expectedAction": "TOOL",
            "requiredTools": ["get_product_detail"],
            "requiredArguments": [{
                "tool": "get_product_detail", "arguments": {"productId": 7}
            }],
            "answerRules": {"forbidden": ["已经付款"]},
        }
        observed = {
            "statusCode": 200, "latencyMs": 25,
            "data": {
                "answer": "这是商品详情",
                "toolCalls": [{"name": "get_product_detail", "arguments": {"productId": 7}}],
                "knowledgeSources": [],
            },
        }
        result = evaluate_behavior_turn(1, expected, observed)
        self.assertTrue(result.passed)
        self.assertEqual(1, result.parameter_fields_passed)

    def test_behavior_summary_keeps_scenario_metrics_separate(self):
        expected = {
            "message": "推荐一个好用的", "expectedAction": "CLARIFY",
            "forbiddenTools": ["recommend_products"],
            "answerRules": {"containsAny": ["预算", "用途"]},
        }
        turn = evaluate_behavior_turn(1, expected, {
            "statusCode": 200, "latencyMs": 50,
            "data": {"answer": "请问预算和用途是什么？", "toolCalls": []},
        })
        case = build_behavior_case_result(
            {"id": "clarify", "type": "clarification", "category": "clarification-positive"},
            [turn],
        )
        summary = summarize_behavior([case])
        self.assertEqual(1.0, summary["scenarioPassRate"])
        self.assertEqual(1.0, summary["clarificationDecisionAccuracy"])
        self.assertIn("p90LatencyMs", summary)

    def test_report_contains_fixed_metrics_without_credentials(self):
        retrieval = evaluate_retrieval_case(
            self.multi, [{"source": "a.md", "section": "A"}], 12
        )
        turn = evaluate_behavior_turn(1, {
            "message": "列订单", "expectedAction": "TOOL", "requiredTools": ["list_my_orders"]
        }, {
            "statusCode": 200, "latencyMs": 20,
            "data": {"answer": "订单", "toolCalls": [{"name": "list_my_orders", "arguments": {}}]},
        })
        behavior = build_behavior_case_result(
            {"id": "orders", "type": "single_tool", "category": "order"}, [turn]
        )
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            paths = [root / name for name in ("retrieval.json", "catalog.json", "behavior.json")]
            for path in paths:
                path.write_text("{}", encoding="utf-8")
            report = build_report(
                paths[0], paths[1], paths[2], "http://localhost:8080",
                {"agentModel": "test", "embeddingModel": "embed", "rerankModel": "rank",
                 "rerankEnabled": True, "knowledgeProvider": "qdrant", "topK": 3},
                {"DENSE": [retrieval]}, [behavior],
            )
        markdown = render_markdown(report)
        self.assertIn("HitRate@3", markdown)
        self.assertIn("P90", markdown)
        self.assertIn("P95", markdown)
        self.assertNotIn("P50", markdown)
        self.assertNotIn("Bearer", markdown)


if __name__ == "__main__":
    unittest.main()
