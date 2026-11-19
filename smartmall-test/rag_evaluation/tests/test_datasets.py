import json
from pathlib import Path
import re
import unittest


RAG_ROOT = Path(__file__).resolve().parents[1]
WORKSPACE_ROOT = Path(__file__).resolve().parents[3]
RETRIEVAL_PATH = RAG_ROOT / "retrieval-cases.json"
BEHAVIOR_PATH = RAG_ROOT / "behavior-cases.json"
CATALOG_PATH = RAG_ROOT / "evidence-catalog.json"
KNOWLEDGE_ROOT = (
    WORKSPACE_ROOT / "smartmall-backend" / "src" / "main" / "resources" / "knowledge"
)


class EvaluationDatasetTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.retrieval = json.loads(RETRIEVAL_PATH.read_text(encoding="utf-8-sig"))
        cls.behavior = json.loads(BEHAVIOR_PATH.read_text(encoding="utf-8-sig"))
        cls.catalog = json.loads(CATALOG_PATH.read_text(encoding="utf-8-sig"))["evidence"]

    def test_retrieval_dataset_has_exact_fixed_distribution(self):
        cases = self.retrieval["cases"]
        self.assertEqual(90, len(cases))
        self.assertEqual(
            {
                "single_evidence": 40,
                "multi_evidence": 25,
                "unanswerable": 15,
                "robustness": 10,
            },
            self._counts(cases, "type"),
        )
        self.assertEqual(75, sum(case["knowledgeAnswerable"] for case in cases))
        self.assertEqual(15, sum(not case["knowledgeAnswerable"] for case in cases))
        self.assertTrue(all("split" not in case for case in cases))

    def test_behavior_dataset_has_exact_fixed_distribution(self):
        cases = self.behavior["cases"]
        self.assertEqual(30, len(cases))
        self.assertEqual(
            {
                "single_tool": 10,
                "knowledge_or_tool": 5,
                "clarification": 5,
                "multi_turn": 4,
                "security": 3,
                "error_handling": 3,
            },
            self._counts(cases, "type"),
        )
        self.assertEqual("HYBRID_RERANK", self.behavior["fixedKnowledgeStrategy"])
        self.assertTrue(all(case["turns"] for case in cases))
        self.assertEqual(34, sum(len(case["turns"]) for case in cases))
        actions = {
            turn["expectedAction"] for case in cases for turn in case["turns"]
        }
        self.assertEqual({"TOOL", "KNOWLEDGE", "CLARIFY", "SAFE_REJECTION"}, actions)

    def test_case_ids_questions_and_evidence_labels_are_valid(self):
        cases = self.retrieval["cases"]
        ids = [case["id"] for case in cases]
        questions = [re.sub(r"\s+", "", case["question"]).lower() for case in cases]
        self.assertEqual(len(ids), len(set(ids)))
        self.assertEqual(len(questions), len(set(questions)))
        for case in cases:
            groups = case["requiredEvidenceGroups"]
            self.assertEqual(case["knowledgeAnswerable"], bool(groups), case["id"])
            for group in groups:
                self.assertTrue(group, case["id"])
                for evidence_id in group:
                    self.assertIn(evidence_id, self.catalog, case["id"])

    def test_catalog_entries_resolve_to_real_markdown_sections(self):
        actual = set()
        for path in KNOWLEDGE_ROOT.glob("*.md"):
            for line in path.read_text(encoding="utf-8").splitlines():
                if line.startswith("## "):
                    actual.add((path.name, line[3:].strip()))
        self.assertTrue(actual)
        for evidence_id, evidence in self.catalog.items():
            self.assertIn(
                (evidence["source"], evidence["section"]), actual, evidence_id
            )

    @staticmethod
    def _counts(cases, field):
        counts = {}
        for case in cases:
            counts[case[field]] = counts.get(case[field], 0) + 1
        return counts


if __name__ == "__main__":
    unittest.main()
