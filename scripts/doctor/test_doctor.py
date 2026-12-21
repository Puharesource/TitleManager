"""Run Doctor's public commands against a disposable Git repository."""

import json
import os
import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DOCTOR = ROOT / "scripts/doctor/main.py"
SAMPLE = "src/main/kotlin/Sample.kt"


class DoctorTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name) / "repository"
        self.root.mkdir()
        self.env = {k: v for k, v in os.environ.items() if not k.startswith("GIT_")}
        self.env.update(
            GIT_CONFIG_GLOBAL=os.devnull, GIT_CONFIG_NOSYSTEM="1", TMPDIR=directory.name
        )
        self.git("init", "-b", "release/3")
        self.git("config", "user.name", "Contributor")
        self.git("config", "user.email", "contributor@example.invalid")
        for path in ("gradle/wrapper", "scripts/formatting"):
            shutil.copytree(
                ROOT / path,
                self.root / path,
                ignore=shutil.ignore_patterns(".gradle", "build"),
            )
        for path in (".gitignore", ".editorconfig", "gradlew"):
            shutil.copy(ROOT / path, self.root)
        self.write(SAMPLE, "val value = 0\n")
        self.write("settings.gradle.kts", 'rootProject.name = "example"\n')
        self.write("build.gradle.kts", 'tasks.register("check")\n')
        self.write("Restored.kt")
        self.write("Old.kt")
        self.write("Deleted.kt", "val gone=2")
        self.write("apps/demo/build.gradle.kts", "")
        self.write("apps/demo/Consumer.kt")
        self.commit("Release")
        self.git("switch", "-c", "candidate")

    def git(self, *args):
        return subprocess.run(
            ["git", *args],
            cwd=self.root,
            env=self.env,
            check=True,
            capture_output=True,
            text=True,
        ).stdout

    def commit(self, title):
        self.git("add", "-A")
        self.git("commit", "-m", title)

    def write(self, name, text="val x=1"):
        path = self.root / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text)

    def doctor(self, mode, *args, target="release/3", status=0):
        target = [] if target is None else ["--target", target]
        result = subprocess.run(
            [sys.executable, DOCTOR, mode, *target, *args],
            check=False,
            cwd=self.root,
            env=self.env,
            stdout=subprocess.PIPE,
            stderr=subprocess.STDOUT,
            text=True,
        )
        self.assertEqual(status, result.returncode, result.stdout)
        return result.stdout

    def test_retired_cleanup_cannot_write_from_a_manifest(self):
        manifest = self.root.parent / "files"
        manifest.write_bytes(b"Old.kt\0")
        self.doctor("initial-cleanup", "--files-from", manifest, target=None, status=2)
        self.assertEqual("", self.git("status", "--porcelain"))

    def test_draft_against_release(self):
        self.write("Restored.kt", "temporary")
        self.git("mv", "Old.kt", "Moved.kt")
        self.git("rm", "Deleted.kt")
        for file in ("package.json", "vite.config.ts", "lint-templates.config.ts"):
            self.write("website/" + file, (ROOT / "website" / file).read_text())
        (self.root / "website/node_modules").symlink_to(ROOT / "website/node_modules")
        self.write("website/test.ts", "const x={ a:1 }   \n")
        self.commit("First change")
        self.assertEqual("val x=1", self.git("show", "HEAD:Moved.kt"))
        self.write("Restored.kt")
        self.write("minecraft/core/Contract.kt", "val api=0")
        self.write("fixtures/Bad.kt")
        self.write(SAMPLE, "val value=3")
        self.commit("Second change")
        self.write("Local.kt")
        self.git("add", "Local.kt")
        self.write("Scratch.kt")
        self.write("Pending.kt")
        self.assertEqual("val x=1", (self.root / "Moved.kt").read_text())
        index = self.git("write-tree")
        output = self.doctor("fix", "--include", "Pending.kt")
        self.assertEqual(index, self.git("write-tree"))
        for path in ["Moved.kt", "Pending.kt"]:
            self.assertEqual("val x = 1\n", (self.root / path).read_text())
        self.assertEqual(
            "val api = 0\n", (self.root / "minecraft/core/Contract.kt").read_text()
        )
        for path in [
            "Local.kt",
            "Scratch.kt",
            "Restored.kt",
            "fixtures/Bad.kt",
            "apps/demo/Consumer.kt",
        ]:
            self.assertEqual("val x=1", (self.root / path).read_text())
        self.assertEqual(
            "const x = { a: 1 }\n", (self.root / "website/test.ts").read_text()
        )
        self.assertFalse((self.root / "Deleted.kt").exists())
        self.assertIn("+val value = 3", output)
        directory = Path(output.split("Diffs: ")[1].splitlines()[0])
        self.assertIn("+val value=3", (directory / "before.patch").read_text())
        after = (directory / "after.patch").read_text()
        self.assertIn("+val value = 3", after)
        self.assertIn("Pending.kt", after)
        self.assertNotIn("Local.kt", after)

    def test_protected_or_unknown_scope_prevents_any_edits(self):
        self.write("website/selected.ts", "const x=1")
        self.write("Added.kt")
        self.commit("First change")
        self.write("website/selected.ts", "const x=2")
        self.assertIn("Protected", self.doctor("fix", status=2))
        self.assertIn("--target", self.doctor("fix", target=None, status=2))
        self.assertIn("merge base", self.doctor("fix", target="missing", status=2))
        self.assertEqual("val x=1", (self.root / "Added.kt").read_text())
        self.assertEqual("const x=2", (self.root / "website/selected.ts").read_text())

    def test_ambiguous_release_target_cannot_select_an_older_tag_for_cleanup(self):
        self.git("switch", "release/3")
        self.git("tag", "release/3")
        self.write("ReleaseOnly.kt")
        self.commit("Advance release beyond the tag")
        self.git("switch", "candidate")
        self.git("merge", "--ff-only", "refs/heads/release/3")
        self.write("Added.kt")
        self.commit("Candidate")
        self.doctor("fix", status=2)
        self.assertEqual("", self.git("status", "--porcelain"))
        self.doctor("fix", target="refs/heads/release/3")
        self.assertEqual("val x=1", (self.root / "ReleaseOnly.kt").read_text())
        self.assertEqual("val x = 1\n", (self.root / "Added.kt").read_text())

    def test_readonly_check_classifies_failures(self):
        self.write("new.py", "print(undefined)\n")
        self.git("add", "new.py")
        before = self.git("diff", "--cached")
        output = self.doctor("check", "--include", "new.py", status=1)
        self.assertIn("F821", output)
        self.assertIn("Blocker", output)
        self.assertIn("BUILD SUCCESSFUL", output)
        self.assertEqual(before, self.git("diff", "--cached"))
        self.assertEqual("", self.git("diff"))
        self.write("new.py", "print('hello')\n")
        self.commit("Fix violation")
        self.assertIn("clean", self.doctor("check"))
        self.assertEqual("", self.git("status", "--porcelain"))
        self.env["DETEKT_JAR"] = "missing.jar"
        self.assertIn("Unavailable", self.doctor("check", status=2))
        report = json.loads((self.root / "build/reports/detekt.json").read_text())
        self.assertEqual("unavailable", report["status"])

    def test_committed_violation_blocks_readonly_pr_update(self):
        self.write(SAMPLE, "val value=3")
        self.commit("Unformatted PR update")
        output = self.doctor("check", status=1)
        self.assertIn("spotlessKotlinCheck", output)
        self.assertIn("Blocker", output)
        self.assertEqual("", self.git("status", "--porcelain"))

    def test_deep_finds_untouched_formatting_without_editing(self):
        output = self.doctor("deep", status=1)
        self.assertIn("Restored.kt", output)
        self.assertEqual("", self.git("status", "--porcelain"))

    def test_binary_and_invalid_text_diffs_are_preserved(self):
        self.write("note.md")
        (self.root / "note.md").write_bytes(b"bad text: \xff\n")
        (self.root / "fixture.bin").write_bytes(b"x\0\x80")
        self.commit("Include binary fixture and invalid UTF-8")
        output = self.doctor("fix")
        directory = Path(output.split("Diffs: ")[1].splitlines()[0])
        after = (directory / "after.patch").read_bytes()
        self.assertIn(b"GIT binary patch", after)
        self.assertIn(b"bad text: \xff", after)
        self.assertEqual((directory / "before.patch").read_bytes(), after)
        self.assertEqual("", self.git("status", "--porcelain"))

    def test_runtime_requires_repeated_standard_and_all_hud_reports(self):
        self.write("note.md", "candidate")
        self.commit("Candidate")
        data = ROOT / "docs/performance/original"
        reports = self.root.parent
        args = ["runtime", "--reports", reports]
        order = []
        for role, ref in [("target", "release/3"), ("candidate", "HEAD")]:
            revision = self.git("rev-parse", ref).strip()
            for index in range(1, 7):
                report = json.loads((data / f"target-{index}.json").read_text())
                report["revision"] = revision
                report["shipped"] = dict(report["workloads"][2], name="shipped")
                order.append(f"{role}-{index}")
                (reports / f"{role}-{index}.json").write_text(json.dumps(report))
            for index in (1, 2):
                live = json.loads((data / f"standard-100-{index}.json").read_text())
                live["metadata"]["revision"] = revision
                (reports / f"standard-{role}-{index}.json").write_text(json.dumps(live))
        (reports / "order.txt").write_text("\n".join(order[::2] + order[1::2]))
        for index in (1, 2):
            args.extend(
                [
                    "--standard",
                    reports / f"standard-target-{index}.json",
                    reports / f"standard-candidate-{index}.json",
                ]
            )
        self.assertIn("two", self.doctor(*args[:-3], status=2))
        output = self.doctor(*args)
        self.assertIn("HUD benchmark", output)
        self.assertEqual(2, output.count("Standard, 100 players"))
        (reports / "target-3.json").unlink()
        self.assertIn("target-3.json", self.doctor(*args, status=2))
        self.assertEqual("", self.git("status", "--porcelain"))


if __name__ == "__main__":
    unittest.main()
