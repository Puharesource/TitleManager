import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest


def report(revision):
    return {
        "revision": revision, "hardware": "Linux", "jvm": "Temurin 25",
        "server": "1.20.4 git-Paper-499 bukkit-api", "ticks": 60, "warmups": 3,
        "workloads": [
            {
                "name": name, "players": 0 if name == "idle" else 100,
                "configuration": "a" * 64,
                "samples": [
                    dict(mainThreadCpuNanos=100, totalCpuNanos=200, allocatedBytes=100, retainedBytes=100)
                    for _ in range(3)
                ]
            }
            for name in ("idle", "static", "default", "heavy", "placeholders")
        ]
    }


class ComparisonTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.path = Path(directory.name)
        self.target = [report("before") for _ in range(6)]
        self.candidate = [report("after") for _ in range(6)]

    def compare(self, expected, limits=None, *options):
        for role, runs in (("target", self.target), ("candidate", self.candidate)):
            for i, run in enumerate(runs, 1):
                (self.path / f"{role}-{i}.json").write_text(json.dumps(run))
        budgets = self.path / "limits.json"
        budgets.write_text(json.dumps(limits or {}))
        result = subprocess.run(
            [sys.executable, Path(__file__).with_name("compare-hud.py"), self.path, budgets, *options],
            text=True, capture_output=True,
        )
        self.assertEqual(expected, result.returncode, result.stdout + result.stderr)
        return result.stdout + result.stderr

    def test_allocation_regression_blocks_until_removed(self):
        for run in self.candidate:
            for sample in run["workloads"][0]["samples"]:
                sample["allocatedBytes"] = 111
        self.assertIn("idle | allocatedBytes | 100 | 111 | +11.0% | BLOCK", self.compare(1))
        self.candidate = [report("fixed") for _ in range(6)]
        self.assertIn("idle | allocatedBytes | 100 | 100 | +0.0% | PASS", self.compare(0))

    def test_strict_boundaries_are_independent(self):
        for run in self.candidate:
            for sample in run["workloads"][0]["samples"]:
                sample.update(mainThreadCpuNanos=105, totalCpuNanos=212, retainedBytes=110)
        output = self.compare(0)
        self.assertIn("mainThreadCpuNanos | 100 | 105 | +5.0% | PASS", output)
        self.assertIn("totalCpuNanos | 200 | 212 | +6.0% | WARN", output)
        self.assertIn("retainedBytes | 100 | 110 | +10.0% | WARN", output)

    def test_overlap_across_processes_makes_large_difference_inconclusive(self):
        for run, cpu in zip(self.candidate, [95, 101, 130, 130, 130, 130]):
            for sample in run["workloads"][0]["samples"]:
                sample["mainThreadCpuNanos"] = cpu
        self.assertIn("mainThreadCpuNanos | 100 | 130 | +30.0% | INCONCLUSIVE", self.compare(0))

    def test_exact_zero_allocation_and_nonpositive_heap_need_no_percentage(self):
        for run in self.target:
            for sample in run["workloads"][0]["samples"]:
                sample.update(allocatedBytes=0, retainedBytes=-100)
        output = self.compare(1)
        self.assertIn("allocatedBytes | 0 | 100 | n/a | BLOCK", output)
        self.assertIn("retainedBytes | -100 | 100 | n/a | INCONCLUSIVE", output)

    def test_a_single_allocation_breaks_an_exact_zero_budget(self):
        for run in self.target + self.candidate:
            for sample in run["workloads"][0]["samples"]:
                sample["allocatedBytes"] = 0
        self.compare(0)
        self.candidate[0]["workloads"][0]["samples"][0]["allocatedBytes"] = 8
        self.assertIn("BLOCK", self.compare(1))

    def test_absolute_limit_blocks_even_without_relative_growth(self):
        self.compare(0, {"static.allocatedBytes": 100})
        self.assertIn("BLOCK (limit 99)", self.compare(1, {"static.allocatedBytes": 99}))

    def test_calibrated_static_limit_blocks_even_if_both_revisions_regress(self):
        github = Path(__file__).resolve().parents[1]
        limits = json.loads((github / "hud-limits.json").read_text())
        archive = github.parent / "docs/performance/original"
        self.target = self.candidate = [
            json.loads((archive / f"target-{i}.json").read_text()) for i in range(1, 7)
        ]
        self.compare(0, limits)
        for run in self.candidate:
            static = next(w for w in run["workloads"] if w["name"] == "static")
            for sample in static["samples"]:
                sample["allocatedBytes"] += 1024 * run["ticks"]
        self.assertRegex(self.compare(1, limits), r"static \| allocatedBytes .*\+0.0% \| BLOCK \(limit ")

    def test_refuses_unmatched_inputs(self):
        self.candidate[-1]["workloads"][1]["configuration"] = "b" * 64
        self.assertIn("candidate-6.json: mismatched", self.compare(2))

    def test_incomplete_measurements_are_errors(self):
        missing = self.candidate.pop()
        self.assertIn("candidate-6.json", self.compare(2))
        self.candidate.append(missing)
        del missing["workloads"][0]["samples"][0]["allocatedBytes"]
        self.assertIn("invalid sample", self.compare(2))
        missing["workloads"].pop()
        self.assertIn("workloads", self.compare(2))

    def test_rejects_empty_candidate_even_during_bootstrap(self):
        for run in self.candidate:
            run["workloads"][1]["samples"].clear()
        self.assertIn("invalid workload", self.compare(2, {}, "--bootstrap"))

    def test_explicit_bootstrap_still_checks_limits(self):
        self.target.clear()
        self.assertIn("target-1.json", self.compare(2))
        self.assertIn("NO BASELINE", self.compare(0, {}, "--bootstrap"))
        self.assertIn("BLOCK (limit 0)", self.compare(1, {"idle.retainedBytes": 0}, "--bootstrap"))


if __name__ == "__main__":
    unittest.main()
