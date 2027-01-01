"""Opt-in acceptance checks at the Gradle/Paper boundary."""

import os
import shutil
import signal
import subprocess
import tempfile
import time
import unittest
from pathlib import Path
from unittest.mock import patch

from eula import accepted

ROOT = Path(__file__).resolve().parents[2]
TASK = ["./gradlew", "--console=plain", "loadTest"]


class LauncherTest(unittest.TestCase):
    def test_clone_opt_in_is_shared_with_linked_worktrees(self):
        with tempfile.TemporaryDirectory() as repo, patch.dict(os.environ):
            os.environ.pop("ACCEPT_MINECRAFT_EULA", None)

            def git(*args):
                subprocess.run(
                    ["git", *args], cwd=repo, capture_output=True, check=True
                )

            git("init")
            self.assertFalse(accepted(repo))
            git(
                "-c",
                "user.name=Test",
                "-c",
                "user.email=test@example.org",
                "-c",
                "commit.gpgSign=false",
                "commit",
                "--allow-empty",
                "-m",
                "Test",
            )
            git("worktree", "add", "--detach", "linked")
            git("config", "--local", "titlemanager.acceptMinecraftEula", "true")
            self.assertTrue(accepted(Path(repo, "linked")))
            os.environ["ACCEPT_MINECRAFT_EULA"] = "false"
            self.assertFalse(accepted(repo))
            git("config", "--local", "--unset", "titlemanager.acceptMinecraftEula")
            os.environ["ACCEPT_MINECRAFT_EULA"] = "true"
            self.assertTrue(accepted(repo))

    def test_explicit_refusal_overrides_environment_before_startup(self):
        result = subprocess.run(
            [*TASK, "-PacceptMinecraftEula=false"],
            check=False,
            cwd=ROOT,
            env={**os.environ, "ACCEPT_MINECRAFT_EULA": "true"},
            capture_output=True,
            text=True,
        )
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("acceptMinecraftEula=true", result.stderr)
        self.assertNotIn("Isolated run:", result.stdout)


@unittest.skipUnless(accepted(), "Minecraft EULA opt-in required")
class LiveTest(unittest.TestCase):
    def launch(self, *, cancel=False, options=()):
        with tempfile.TemporaryFile(mode="w+") as output:
            with subprocess.Popen(
                [*TASK, *options], cwd=ROOT, stdout=output, stderr=subprocess.STDOUT
            ) as gradle:
                pid = None
                started = time.monotonic()
                while gradle.poll() is None and time.monotonic() - started < 300:
                    text = os.pread(output.fileno(), output.tell(), 0).decode()
                    if "Isolated run: " in text:
                        run = Path(text.split("Isolated run: ")[1].splitlines()[0])
                        if (run / "console.log").exists() and (
                            run / "clients.log"
                        ).exists():
                            if (
                                cancel
                                and "Joined TM" not in (run / "clients.log").read_text()
                            ):
                                time.sleep(0.1)
                                continue
                            client_pid = int((run / "clients.pid").read_text())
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
            with self.assertRaises(ProcessLookupError):
                os.kill(client_pid, 0)
            self.output = text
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

    def test_rejects_another_players_sidebar(self):
        with tempfile.TemporaryDirectory() as config:
            defaults = (
                ROOT / "apps/bukkit-plugin/src/main/resources/DefaultConfigs"
            )
            sidebar = (
                (defaults / "sidebar.yml").read_text().replace("%{name}", "TM0001")
            )
            shutil.copyfile(defaults / "config.yml", Path(config, "config.yml"))
            Path(config, "sidebar.yml").write_text(sidebar)
            status, log = self.launch(options=[f"-PloadTestConfig={config}"])
        self.assertNotEqual(status, 0)
        self.assertRegex(self.output, r"TM(000[2-9]|0010).*Sidebar.*TM0001")
        self.assertIn("Stopping server", log)

    def test_reports_missing_actionbar(self):
        with tempfile.TemporaryDirectory() as config:
            defaults = ROOT / "apps/bukkit-plugin/src/main/resources/DefaultConfigs"
            shutil.copyfile(defaults / "config.yml", Path(config, "config.yml"))
            welcome = (defaults / "welcome.yml").read_text()
            Path(config, "welcome.yml").write_text(
                "\n".join(
                    line for line in welcome.splitlines() if "actionbar:" not in line
                )
            )
            status, log = self.launch(options=[f"-PloadTestConfig={config}"])
        self.assertNotEqual(status, 0)
        self.assertRegex(self.output, r"TM[0-9]{4}.*missing.*Actionbar")
        self.assertIn("Stopping server", log)

    def test_repeatable_startup(self):
        for _ in range(2):
            status, log = self.launch()
            self.assertEqual(status, 0, log[-1500:])
            self.assertIn("Mode: normal", log)
            self.assertIn("All clients verified", self.output)
            for index in range(1, 11):
                self.assertRegex(
                    self.output,
                    rf"Verified TM{index:04} Title=\d+ms Actionbar=\d+ms "
                    rf"Player list=Skyhaven Sidebar=TM{index:04}",
                )
                self.assertIn(f"TM{index:04} joined the game", log)
                self.assertIn(f"TM{index:04} left the game", log)
            self.assertIn("Stopping server", log)
