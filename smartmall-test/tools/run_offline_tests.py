from __future__ import annotations

import argparse
from dataclasses import dataclass
from pathlib import Path
import sys
import time
import traceback
import unittest
import xml.etree.ElementTree as ET


PROJECT_ROOT = Path(__file__).resolve().parents[1]
if str(PROJECT_ROOT) not in sys.path:
    sys.path.insert(0, str(PROJECT_ROOT))

DEFAULT_TESTS = (
    "rag_evaluation.tests.test_datasets",
    "rag_evaluation.tests.test_evaluator",
)


@dataclass
class TestRecord:
    test: unittest.case.TestCase
    duration_seconds: float
    outcome: str
    details: str = ""


class RecordingResult(unittest.TextTestResult):
    def __init__(self, *args, **kwargs):
        super().__init__(*args, **kwargs)
        self.records: list[TestRecord] = []
        self._started_at: float = 0.0

    def startTest(self, test):  # noqa: N802 - unittest API
        self._started_at = time.perf_counter()
        super().startTest(test)

    def addSuccess(self, test):  # noqa: N802 - unittest API
        self._record(test, "success")
        super().addSuccess(test)

    def addFailure(self, test, err):  # noqa: N802 - unittest API
        self._record(test, "failure", self._exc_info_to_string(err, test))
        super().addFailure(test, err)

    def addError(self, test, err):  # noqa: N802 - unittest API
        self._record(test, "error", self._exc_info_to_string(err, test))
        super().addError(test, err)

    def addSkip(self, test, reason):  # noqa: N802 - unittest API
        self._record(test, "skipped", reason)
        super().addSkip(test, reason)

    def _record(self, test, outcome: str, details: str = "") -> None:
        self.records.append(
            TestRecord(
                test=test,
                duration_seconds=time.perf_counter() - self._started_at,
                outcome=outcome,
                details=details,
            )
        )


def _write_junit_xml(path: Path, result: RecordingResult, elapsed: float) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    suite = ET.Element(
        "testsuite",
        {
            "name": "smartmall.python.offline",
            "tests": str(result.testsRun),
            "failures": str(len(result.failures)),
            "errors": str(len(result.errors)),
            "skipped": str(len(result.skipped)),
            "time": f"{elapsed:.6f}",
        },
    )
    for record in result.records:
        test_id = record.test.id()
        class_name, _, method_name = test_id.rpartition(".")
        case = ET.SubElement(
            suite,
            "testcase",
            {
                "classname": class_name,
                "name": method_name,
                "time": f"{record.duration_seconds:.6f}",
            },
        )
        if record.outcome == "failure":
            ET.SubElement(case, "failure", {"message": "assertion failed"}).text = record.details
        elif record.outcome == "error":
            ET.SubElement(case, "error", {"message": "test execution error"}).text = record.details
        elif record.outcome == "skipped":
            ET.SubElement(case, "skipped", {"message": record.details})

    ET.indent(suite, space="  ")
    ET.ElementTree(suite).write(path, encoding="utf-8", xml_declaration=True)


def main() -> int:
    parser = argparse.ArgumentParser(
        description="Run SmartMall offline evaluation tests and write JUnit XML"
    )
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("tests", nargs="*", default=DEFAULT_TESTS)
    args = parser.parse_args()

    suite = unittest.defaultTestLoader.loadTestsFromNames(args.tests)
    runner = unittest.TextTestRunner(verbosity=2, resultclass=RecordingResult)
    started = time.perf_counter()
    try:
        result = runner.run(suite)
    except BaseException:  # Ensure Jenkins receives a report for runner-level failures.
        args.output.parent.mkdir(parents=True, exist_ok=True)
        suite_element = ET.Element(
            "testsuite",
            {
                "name": "smartmall.python.offline",
                "tests": "1",
                "failures": "0",
                "errors": "1",
                "skipped": "0",
            },
        )
        case = ET.SubElement(
            suite_element,
            "testcase",
            {"classname": "offline.runner", "name": "run"},
        )
        ET.SubElement(case, "error", {"message": "test runner error"}).text = traceback.format_exc()
        ET.indent(suite_element, space="  ")
        ET.ElementTree(suite_element).write(
            args.output, encoding="utf-8", xml_declaration=True
        )
        raise
    elapsed = time.perf_counter() - started
    _write_junit_xml(args.output, result, elapsed)
    print(f"JUnit XML: {args.output.resolve()}")
    return 0 if result.wasSuccessful() else 1


if __name__ == "__main__":
    raise SystemExit(main())
