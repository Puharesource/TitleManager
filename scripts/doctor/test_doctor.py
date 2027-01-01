"""Run Doctor's public commands against a disposable Git repository."""

import hashlib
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

    def runtime_reports(self):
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
        return args

    def test_runtime_requires_repeated_standard_and_all_hud_reports(self):
        self.write("note.md", "candidate")
        self.commit("Candidate")
        args = self.runtime_reports()
        reports = self.root.parent
        self.assertIn("two", self.doctor(*args[:-3], status=2))
        output = self.doctor(*args)
        self.assertIn("HUD benchmark", output)
        self.assertEqual(2, output.count("Standard, 100 players"))
        (reports / "target-3.json").unlink()
        self.assertIn("target-3.json", self.doctor(*args, status=2))
        self.assertEqual("", self.git("status", "--porcelain"))

    def test_runtime_requires_join_measurements_and_matched_skyhaven_benchmarks(self):
        import control
        from evidence import hud_comparisons

        self.write("note.md", "candidate")
        self.commit("Candidate")
        args = self.runtime_reports()
        path = self.root.parent / "standard-target-1.json"
        report = json.loads(path.read_text())
        del report["phases"]["join"]["plugin"]["mainAllocatedBytes"]
        path.write_text(json.dumps(report))
        self.assertIn("mainAllocatedBytes", self.doctor(*args, status=2))

        reports = self.root.parent
        target = self.git("rev-parse", "release/3").strip()
        tip = self.git("rev-parse", "HEAD").strip()
        revisions = {"target": target, "candidate": tip}
        with self.assertRaisesRegex(ValueError, "matched-reports"):
            hud_comparisons(reports, revisions, control.SKYHAVEN_CONTROL, None)
        matched = reports / "matched"
        matched.mkdir()
        shutil.copy(reports / "order.txt", matched)
        for i in range(1, 7):
            for role in revisions:
                path = reports / f"{role}-{i}.json"
                data = json.loads(path.read_text())
                if role == "target":
                    data["revision"] = control.SKYHAVEN_CONTROL
                data["shipped"]["configuration"] = control.SKYHAVEN_CONFIG
                if role == "candidate":
                    path.write_text(json.dumps(data))
                (matched / path.name).write_text(json.dumps(data))

        def compare():
            return hud_comparisons(reports, revisions, control.SKYHAVEN_CONTROL, matched)

        self.assertEqual([reports, matched], compare())
        path = matched / "candidate-1.json"
        path.write_text(path.read_text() + " ")
        with self.assertRaisesRegex(ValueError, "candidate"):
            compare()
        shutil.copy(reports / path.name, path)
        path = matched / "target-3.json"
        data = json.loads(path.read_text())
        data["shipped"]["configuration"] = "different"
        path.write_text(json.dumps(data))
        with self.assertRaisesRegex(ValueError, "Skyhaven"):
            compare()

    def test_skyhaven_preserves_main_and_rejects_changed_inputs(self):
        import contextlib
        from unittest.mock import patch

        import control
        from evidence import validate_standard

        self.git("switch", "release/3")
        root = "testing/load-test/"
        resources = "apps/bukkit-plugin/src/main/resources/DefaultConfigs/"
        scripts = ["run.py", "eula.py", "metrics.py", "standard.py", "build.gradle.kts"]
        for name in [
            *scripts,
            "AppHost.java",
            "server.properties",
            "fixtures/test.yml",
        ]:
            self.write(root + name, "same")
        self.write(resources + "sidebar.yml", "original")
        self.commit("Original displays")
        target = self.git("rev-parse", "HEAD").strip()
        self.git("switch", "candidate")
        self.git("merge", "--ff-only", "release/3")
        self.write(root + "src/main/kotlin/Standard.kt", "Skyhaven")
        self.write(resources + "sidebar.yml", "Skyhaven")
        self.commit("First measured Skyhaven build")
        matched = self.git("rev-parse", "HEAD").strip()
        self.write("note.md", "candidate")
        self.commit("Candidate")
        tip = self.git("rev-parse", "HEAD").strip()
        revisions = {"target": target, "candidate": tip}
        self.runtime_reports()

        def sha(text):
            return hashlib.sha256(text.encode()).hexdigest()

        def report(role, index, revision, label):
            path = self.root.parent / f"standard-{role}-{index}.json"
            data = json.loads(
                (self.root.parent / f"standard-target-{index}.json").read_text()
            )
            workload = dict.fromkeys(scripts, sha("same"))
            if revision != target:
                workload["src/main/kotlin/Standard.kt"] = sha(label)
            data["metadata"].update(
                revision=revision,
                workload=workload,
                config={"sidebar.yml": sha(label)},
                fixtures={"test.yml": sha("same")},
                launcherSha256=sha("same"),
                serverSettingsSha256=sha("same"),
            )
            if role == "repeat":
                data["phases"]["join"]["ticks"] += 500
            path.write_text(json.dumps(data))
            return path

        original, repeated = [], []
        for i in (1, 2):
            original.append(
                (
                    report("target", i, target, "original"),
                    report("candidate", i, tip, "Skyhaven"),
                )
            )
            repeated.append(
                (
                    report("control", i, matched, "Skyhaven"),
                    report("repeat", i, tip, "Skyhaven"),
                )
            )

        def verify():
            return validate_standard(
                original, revisions, control=matched, matched=repeated
            )

        with (
            contextlib.chdir(self.root),
            patch.object(control, "SKYHAVEN_TARGET", target),
            patch.object(control, "SKYHAVEN_CONTROL", matched),
        ):
            self.assertEqual(repeated, verify())
            with self.assertRaisesRegex(ValueError, "repeated"):
                validate_standard(
                    original,
                    revisions,
                    control=matched,
                    matched=[
                        (a, b)
                        for (a, _), (_, b) in zip(repeated, original, strict=True)
                    ],
                )
            for column, key in [
                (0, "workload"),
                (0, "config"),
                (0, "hostSha256"),
                (1, "fixtures"),
            ]:
                paths = [
                    pair[column] for pair in original + (repeated if column else [])
                ]
                saved = [p.read_bytes() for p in paths]
                for path in paths:
                    data = json.loads(path.read_text())
                    data["metadata"][key] = {"wrong": "digest"}
                    path.write_text(json.dumps(data))
                with self.assertRaises(ValueError):
                    verify()
                for path, content in zip(paths, saved, strict=True):
                    path.write_bytes(content)

    def test_matched_control_keeps_original_runs_and_checks_the_entire_control(self):
        names = {
            "scoreboard.yml": "sidebar.yml",
            "announcer.yml": "announcements.yml",
            "hooks.yml": "integrations.yml",
        }
        source = "apps/bukkit-plugin/src/main/kotlin/dev/tarkan/titlemanager/bukkit/configuration/ConfigurationFiles.kt"
        resources = "modules/bukkit/defaults/src/main/resources/"
        client = "testing/hud-client/build.gradle.kts"
        self.git("switch", "release/3")
        self.write(source, "// " + " ".join(names) + "\n")
        self.write(
            "build.gradle.kts",
            'tasks.register("check")\n// :apps:load-test:installDist workingDir("apps/load-test")\n',
        )
        for directory in ("DefaultConfigs/", "LegacyConfigs/"):
            for name in names:
                if directory == "DefaultConfigs/" or name != "hooks.yml":
                    self.write(resources + directory + name, "enabled: true\n")

        digest = hashlib.sha256(b"enabled: true\n").hexdigest()

        def load_files(root, sidebar):
            self.write(root + "AppHost.java", "// test\n")
            self.write(root + "server.properties", "server-ip=127.0.0.1\n")
            scripts = [
                "run.py",
                "eula.py",
                "metrics.py",
                "standard.py",
                "build.gradle.kts",
            ]
            for script in scripts:
                content = "// test\n" if script.endswith("kts") else f"# {root}\n"
                self.write(root + script, content)
            fixtures = {}
            for mode in ("static", "animated"):
                for file in ("player-list.yml", sidebar):
                    path = f"{mode}/{file}"
                    self.write(root + "fixtures/" + path, "enabled: true\n")
                    fixtures[path] = digest
            return {
                "fixtures": fixtures,
                "launcherSha256": hashlib.sha256(b"// test\n").hexdigest(),
                "serverSettingsSha256": hashlib.sha256(
                    b"server-ip=127.0.0.1\n"
                ).hexdigest(),
                "workload": {
                    path: hashlib.sha256(
                        (self.root / root / path).read_bytes()
                    ).hexdigest()
                    for path in scripts
                },
            }

        before = load_files("apps/load-test/", "scoreboard.yml")
        self.commit("Old configuration names")
        self.git("switch", "candidate")
        self.git("merge", "--ff-only", "release/3")
        self.write(client, "// :minecraft:core\n")
        after = load_files("testing/load-test/", "sidebar.yml")
        self.commit("New configuration names")
        self.git("switch", "-c", "control", "release/3")
        self.git("restore", "--source", "candidate", "--", "testing")
        self.write(client, "// :modules:core\n")
        self.write(
            "build.gradle.kts",
            'tasks.register("check")\n// :testing:load-test:installDist workingDir("testing/load-test")\n',
        )
        self.write(
            "settings.gradle.kts",
            'rootProject.name = "example"\n\ninclude("testing:hud-client")\ninclude("testing:load-test")\n',
        )
        self.write(source, "// " + " ".join(names.values()) + "\n")
        for old, new in names.items():
            for path in (self.root / resources).glob(f"*/{old}"):
                path.rename(path.with_name(new))
        self.commit("Match candidate load test and filenames")
        control = self.git("rev-parse", "HEAD").strip()
        self.git("switch", "candidate")
        args = self.runtime_reports()
        args.extend(["--matched-control", control])
        for i in (1, 2):
            target = self.root.parent / f"standard-target-{i}.json"
            tip = self.root.parent / f"standard-candidate-{i}.json"
            left = self.root.parent / f"control-{i}.json"
            right = self.root.parent / f"repeat-{i}.json"
            original = json.loads(target.read_text())
            candidate = json.loads(tip.read_text())
            original["metadata"].update(before, config=dict.fromkeys(names, digest))
            candidate["metadata"].update(
                after, config=dict.fromkeys(names.values(), digest)
            )
            target.write_text(json.dumps(original))
            tip.write_text(json.dumps(candidate))
            candidate["phases"]["join"]["ticks"] += 500
            right.write_text(json.dumps(candidate))
            candidate["metadata"]["revision"] = control
            left.write_text(json.dumps(candidate))
            args.extend(["--matched-standard", left, right])
        output = self.doctor(*args)
        self.assertIn(control, output)
        self.assertIn("two", self.doctor(*args[:-3], status=2))
        self.assertIn("--standard", self.doctor(*args[:3], *args[9:], status=2))
        self.assertIn("repeated", self.doctor(*args[:-1], tip, status=2))
        self.assertIn("Stale", self.doctor(*args[:-2], target, right, status=2))
        original["metadata"]["dirty"] = True
        target.write_text(json.dumps(original))
        self.assertIn("clean checkout", self.doctor(*args, status=2))
        original["metadata"]["dirty"] = False
        target.write_text(json.dumps(original))

        def change(section, key):
            backups = []
            for i in (1, 2):
                path = self.root.parent / f"standard-target-{i}.json"
                backups.append((path, path.read_text()))
                data = json.loads(path.read_text())
                data["metadata"][section][key] = "changed"
                path.write_text(json.dumps(data))
            result = self.doctor(*args, status=2)
            for path, content in backups:
                path.write_text(content)
            return result

        self.assertIn("config", change("config", "scoreboard.yml"))
        self.assertIn("scripts", change("workload", "run.py"))
        wrong_parent = self.git("rev-parse", "release/3").strip()
        invalid = [wrong_parent if arg == control else arg for arg in args]
        self.assertIn("direct child", self.doctor(*invalid, status=2))
        for path in self.root.parent.glob("*.json"):
            data = json.loads(path.read_text())
            if "metadata" in data:
                data["metadata"]["config"]["extra.yml"] = "invented"
                path.write_text(json.dumps(data))
        self.assertIn("generated config", self.doctor(*args, status=2))
        self.git("switch", "control")
        self.write(SAMPLE, "val value = 2\n")
        self.git("add", SAMPLE)
        self.git("commit", "--amend", "--no-edit")
        fake = self.git("rev-parse", "HEAD").strip()
        self.git("switch", "candidate")
        invalid = [fake if arg == control else arg for arg in args]
        self.assertIn("Control tree", self.doctor(*invalid, status=2))
        self.assertEqual(2, output.count("Standard, 100 players"))
        self.assertEqual("", self.git("status", "--porcelain"))


if __name__ == "__main__":
    unittest.main()
