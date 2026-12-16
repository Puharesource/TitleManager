"""Acceptance checks on real server measurements through Gradle."""
import json
import os
from pathlib import Path
import subprocess
import unittest


@unittest.skipUnless(os.getenv("ACCEPT_MINECRAFT_EULA") == "true", "Minecraft EULA opt-in required")
class MetricsTest(unittest.TestCase):
    def measure(self, players, *options):
        result = subprocess.run([
            "./gradlew", "--console=plain", "loadTest", "-PacceptMinecraftEula=true",
            f"-PloadTestPlayers={players}", *options
        ], cwd=Path(__file__).resolve().parents[2], capture_output=True, text=True, timeout=360)
        self.assertEqual(result.returncode, 0, (result.stdout + result.stderr)[-3000:])
        paths = [line.removeprefix("Performance report: ") for line in result.stdout.splitlines()
                 if line.startswith("Performance report: ")]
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
        self.assertEqual(Path(report["jfr"]).read_bytes()[:4], b"FLR\x00")
