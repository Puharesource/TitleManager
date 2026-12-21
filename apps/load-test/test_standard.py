"""Standard acceptance at the Gradle-driven Paper boundary."""

import json
import subprocess
import tempfile
import unittest
from pathlib import Path

from eula import accepted


@unittest.skipUnless(accepted(), "Minecraft EULA opt-in required")
class StandardTest(unittest.TestCase):
    def test_standard_workload(self):
        result = subprocess.run(
            [
                "./gradlew",
                "--console=plain",
                "loadTest",
                "-PloadTestProfile=standard",
            ],
            check=False,
            cwd=Path(__file__).resolve().parents[2],
            capture_output=True,
            text=True,
            timeout=420,
        )
        self.assertEqual(result.returncode, 0, (result.stdout + result.stderr)[-10000:])
        self.assertIn("Performance report: ", result.stdout[-2000:])
        path = result.stdout.split("Performance report: ")[1].splitlines()[0]
        report = json.loads(Path(path).read_text())
        self.assertEqual(report["metadata"]["players"], 100)
        self.assertEqual(report["metadata"]["profile"], "standard")
        self.assertEqual(result.stdout.count("Verified TM"), 100)
        phases = report["phases"]
        self.assertEqual(phases["join"]["finalPlayers"], 100)
        self.assertEqual(phases["steady"]["maxPlayers"], 100)
        self.assertEqual(phases["disconnect"]["finalPlayers"], 0)
        self.verify_workloads(report)
        self.verify_comparison(path, report)

    def verify_workloads(self, report):
        for phase in [
            "steady",
            "reload-static",
            "static",
            "reload-animated",
            "animated",
        ]:
            with self.subTest(phase=phase):
                sample = report["phases"][phase]
                self.assertEqual(sample["verifiedPlayers"], 100)
                self.assertEqual(sample["finalPlayers"], 100)
                if not phase.startswith("reload-"):
                    self.assertGreaterEqual(sample["ticks"], 100)
                    self.assertGreater(sample["server"]["retainedBytes"], 0)
        self.assertIn("animated/scoreboard.yml", report["metadata"]["fixtures"])
        for phase in ["broadcast", "world-change", "world-broadcast"]:
            self.assertEqual(report["phases"][phase]["verifiedPlayers"], 100)
            self.assertGreater(report["phases"][phase]["plugin"]["mainCalls"], 0)
        self.assertEqual(report["phases"]["broadcast"]["recipients"], 100)
        self.assertEqual(report["phases"]["world-change"]["recipients"], 50)
        self.assertEqual(report["phases"]["world-broadcast"]["recipients"], 50)
        metadata = report["metadata"]
        self.assertEqual(len(metadata["hostSha256"]), 64)
        self.assertGreater(metadata["physicalMemoryBytes"], 0)
        self.assertIn("standard.py", metadata["workload"])
        self.assertIn("src/main/kotlin/Standard.kt", metadata["workload"])
        self.assertIn("animations/right-to-left.txt", metadata["config"])
        self.assertEqual(report["phases"]["join"]["verifiedPlayers"], 100)

    def verify_comparison(self, path, report):
        compare = Path(__file__).with_name("compare_standard.py")
        result = subprocess.run(
            ["python3", compare, path, path],
            check=False,
            text=True,
            capture_output=True,
        )
        if report["metadata"]["dirty"]:
            self.assertNotEqual(result.returncode, 0)
            self.assertIn("clean", result.stderr)
            return
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn(report["metadata"]["revision"], result.stdout)
        self.assertIn("world-broadcast", result.stdout)
        with tempfile.TemporaryDirectory() as directory:
            candidate = Path(directory) / "candidate.json"
            report["metadata"]["fixtures"]["animated/scoreboard.yml"] = "changed"
            candidate.write_text(json.dumps(report))
            result = subprocess.run(
                ["python3", compare, path, candidate],
                check=False,
                text=True,
                capture_output=True,
            )
            self.assertNotEqual(result.returncode, 0)
            self.assertIn("fixtures", result.stderr)
