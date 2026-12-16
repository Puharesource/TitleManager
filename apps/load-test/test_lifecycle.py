"""Opt-in acceptance checks at the Gradle/Paper boundary."""
import os
from pathlib import Path
import signal
import subprocess
import tempfile
import time
import unittest


ROOT = Path(__file__).resolve().parents[2]
TASK = ["./gradlew", "--console=plain", "loadTest"]


class LauncherTest(unittest.TestCase):
    def test_requires_explicit_acceptance(self):
        result = subprocess.run(TASK, cwd=ROOT, capture_output=True, text=True)
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("acceptMinecraftEula=true", result.stderr)
        self.assertNotIn("Isolated run:", result.stdout)


@unittest.skipUnless(os.getenv("ACCEPT_MINECRAFT_EULA") == "true", "Minecraft EULA opt-in required")
class LiveTest(unittest.TestCase):
    def launch(self, *, cancel=False, options=()):
        with tempfile.TemporaryFile(mode="w+") as output:
            with subprocess.Popen([*TASK, "-PacceptMinecraftEula=true", *options], cwd=ROOT,
                                  stdout=output, stderr=subprocess.STDOUT) as gradle:
                pid = None
                started = time.monotonic()
                while gradle.poll() is None and time.monotonic() - started < 300:
                    text = os.pread(output.fileno(), output.tell(), 0).decode()
                    if "Isolated run: " in text:
                        run = Path(text.split("Isolated run: ")[1].splitlines()[0])
                        if (run / "console.log").exists():
                            pid = int((run / "paper.pid").read_text())
                            if cancel:
                                gradle.send_signal(signal.SIGINT)
                            break
                    time.sleep(0.2)
                gradle.wait(timeout=180)
                output.seek(0)
                text = output.read()
            self.assertIsNotNone(pid, text[-1500:])
            for _ in range(120):
                if not run.exists():
                    break
                time.sleep(0.5)
            self.assertFalse(run.exists(), text[-1500:])
            with self.assertRaises(ProcessLookupError):
                os.kill(pid, 0)
            return gradle.returncode, run.with_suffix(".log").read_text()

    def test_cancellation(self):
        status, _ = self.launch(cancel=True)
        self.assertNotEqual(status, 0)

    def test_safe_mode(self):
        with tempfile.TemporaryDirectory() as config:
            Path(config, "advanced.yml").write_text("unknownSetting: true\n")
            status, log = self.launch(options=[f"-PloadTestConfig={config}"])
        self.assertNotEqual(status, 0)
        self.assertIn("started in safe mode", log)
        self.assertIn("unknownSetting", log)

    def test_repeatable_startup(self):
        for _ in range(2):
            status, log = self.launch()
            self.assertEqual(status, 0, log[-1500:])
            self.assertIn("Mode: normal", log)
            self.assertIn("Stopping server", log)
