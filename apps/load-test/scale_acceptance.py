"""Opt-in scaling and stability checks at the Gradle-driven Paper boundary."""

import json
import os
import signal
import subprocess
import tempfile
import time
import unittest
from pathlib import Path

from eula import accepted


@unittest.skipUnless(accepted(), "Minecraft EULA opt-in required")
class ScaleTest(unittest.TestCase):
    def reports(self, profile, *options):
        result = subprocess.run(
            [
                "./gradlew",
                "--console=plain",
                "loadTest",
                f"-PloadTestProfile={profile}",
                *options,
            ],
            check=False,
            cwd=Path(__file__).resolve().parents[2],
            capture_output=True,
            text=True,
            timeout=900,
        )
        self.assertEqual(result.returncode, 0, (result.stdout + result.stderr)[-10000:])
        return [
            json.loads(Path(line.removeprefix("Performance report: ")).read_text())
            for line in result.stdout.splitlines()
            if line.startswith("Performance report: ")
        ]

    def test_stress(self):
        reports = self.reports("stress")
        self.assertEqual(
            [report["metadata"]["players"] for report in reports], [500, 1000]
        )
        for count, report in zip((500, 1000), reports):
            self.assertEqual(report["metadata"]["profile"], "stress")
            steady = report["phases"]["steady"]
            self.assertEqual(steady["verifiedPlayers"], count)
            self.assertEqual(steady["finalPlayers"], count)
            self.assertGreater(steady["server"]["tickP99Ms"], 0)
            self.assertGreater(steady["server"]["cpuMs"], 0)
            self.assertGreater(steady["server"]["retainedBytes"], 0)
            self.assertGreaterEqual(steady["plugin"]["pendingMax"], 0)
            self.assertGreater(steady["hudPackets"], count)
            self.assertGreater(steady["hudBytes"], steady["hudPackets"])
            self.assertIn("saturated", report["clients"])
            self.assertEqual(report["phases"]["disconnect"]["finalPlayers"], 0)

    def test_soak(self):
        (report,) = self.reports("soak", "-PloadTestCycles=2")
        self.assertEqual(report["metadata"]["profile"], "soak")
        self.assertEqual(report["metadata"]["cycles"], 2)
        self.assertIn("saturated", report["clients"])
        for cycle in (1, 2):
            for phase in ("steady", "reload-animated", "world-change", "reload-steady"):
                sample = report["phases"][f"{cycle}-{phase}"]
                self.assertEqual(sample["verifiedPlayers"], 100)
                self.assertEqual(sample["finalPlayers"], 100)
            active = report["phases"][f"{cycle}-steady"]["resources"]
            self.assertEqual(active["playerContexts"], 100)
            self.assertEqual(active["cacheEntries"], 100)
            self.assertGreater(active["liveJobs"], 0)
            clean = report["phases"][f"{cycle}-cleanup"]
            self.assertEqual(clean["finalPlayers"], 0)
            self.assertGreater(clean["resources"]["platformThreads"], 0)
            self.assertIn("retainedPlayers", clean["resources"])
        for population in ("steady", "cleanup"):
            change = report["growth"][population]
            for metric in (
                "retainedBytes",
                "platformThreads",
                "liveJobs",
                "cacheEntries",
                "playerContexts",
            ):
                self.assertIn(metric, change)

    def test_interrupted_generator(self):
        # Induce measurable scheduling lag, then stop only this run's client JVM.
        with (
            tempfile.TemporaryFile(mode="w+") as output,
            subprocess.Popen(
                [
                    "./gradlew",
                    "--console=plain",
                    "loadTest",
                    "-PloadTestProfile=stress",
                ],
                cwd=Path(__file__).resolve().parents[2],
                stdout=output,
                stderr=subprocess.STDOUT,
            ) as task,
        ):
            deadline = time.monotonic() + 180
            while task.poll() is None and time.monotonic() < deadline:
                text = os.pread(output.fileno(), output.tell(), 0).decode()
                if "Isolated run: " in text:
                    run = Path(text.split("Isolated run: ")[1].splitlines()[0])
                    log = run / "clients.log"
                    if log.exists() and "Verified TM" in log.read_text():
                        pid = int((run / "clients.pid").read_text())
                        os.kill(pid, signal.SIGSTOP)
                        try:
                            time.sleep(1)
                        finally:
                            os.kill(pid, signal.SIGCONT)
                        time.sleep(0.5)
                        os.kill(pid, signal.SIGTERM)
                        break
                time.sleep(0.2)
            else:
                self.fail("Stress generator never started")
            self.assertNotEqual(task.wait(timeout=120), 0)
            output.seek(0)
            self.assertIn("Incomplete workload:", output.read())
        report = json.loads(run.with_suffix(".incomplete.json").read_text())
        self.assertEqual(report["status"], "incomplete")
        self.assertTrue(report["clients"]["saturated"])
        self.assertGreater(report["clients"]["verifiedSessions"], 0)
        self.assertLess(report["clients"]["verifiedSessions"], 500)
        self.assertFalse(run.with_suffix(".json").exists())
