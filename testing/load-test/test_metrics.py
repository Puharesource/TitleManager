"""Acceptance checks on real server measurements through Gradle."""

import json
import subprocess
import unittest
from pathlib import Path

from eula import accepted


@unittest.skipUnless(accepted(), "Minecraft EULA opt-in required")
class MetricsTest(unittest.TestCase):
    def measure(self, players, *options):
        result = subprocess.run(
            [
                "./gradlew",
                "--console=plain",
                "loadTest",
                f"-PloadTestPlayers={players}",
                *options,
            ],
            check=False,
            cwd=Path(__file__).resolve().parents[2],
            capture_output=True,
            text=True,
            timeout=360,
        )
        self.assertEqual(result.returncode, 0, (result.stdout + result.stderr)[-3000:])
        paths = [
            line.removeprefix("Performance report: ")
            for line in result.stdout.splitlines()
            if line.startswith("Performance report: ")
        ]
        self.assertEqual(len(paths), 1)
        return json.loads(Path(paths[0]).read_text())

    def test_idle_separates_diagnostics_from_ticks_without_players(self):
        report = self.measure(0)
        self.assertGreater(report["phases"]["setup"]["plugin"]["mainMeanMs"], 0)
        idle = report["phases"]["idle"]
        self.assertGreaterEqual(idle["ticks"], 100)
        self.assertGreater(idle["server"]["tickP99Ms"], idle["plugin"]["mainP99Ms"])
        self.assertEqual(idle["maxPlayers"], 0)
        self.assertNotIn("jfr", report)

        self.assertGreater(idle["server"]["cpuMs"], 0)
        self.assertGreater(idle["server"]["allocatedBytes"], 0)
        self.assertGreater(idle["server"]["retainedBytes"], 0)
        self.assertGreaterEqual(idle["server"]["gcPauseMs"], 0)
        self.assertGreaterEqual(idle["plugin"]["pendingMax"], 0)
        self.assertGreater(report["phases"]["setup"]["plugin"]["mainAllocatedBytes"], 0)
        self.assertEqual(len(report["metadata"]["revision"]), 40)
        self.assertTrue(Path(report["ticksFile"]).exists())

    def test_explicit_recording(self):
        report = self.measure(0, "-PloadTestJfr=true")
        with Path(report["jfr"]).open("rb") as recording:
            self.assertEqual(recording.read(4), b"FLR\x00")

    def test_one_player_costs_separate_from_join_and_client_process(self):
        report = self.measure(1)
        self.assertGreater(report["clients"]["cpuMs"], 0)
        self.assertGreater(report["clients"]["allocatedBytes"], 0)
        self.assertGreater(report["clients"]["hudPackets"], 0)
        self.assertGreater(
            report["clients"]["hudBytes"], report["clients"]["hudPackets"]
        )
        self.assertGreater(report["phases"]["join"]["plugin"]["asyncCalls"], 0)
        steady = report["phases"]["steady"]
        self.assertEqual(steady["maxPlayers"], 1)
        self.assertGreaterEqual(steady["ticks"], 100)
        self.assertGreater(steady["plugin"]["mainMeanMs"], 0)
        self.assertGreater(steady["plugin"]["mainCpuMs"], 0)
        self.assertGreater(steady["server"]["retainedBytes"], 0)
        self.assertEqual(report["phases"]["disconnect"]["finalPlayers"], 0)
        self.assertGreater(report["phases"]["disconnect"]["server"]["retainedBytes"], 0)
