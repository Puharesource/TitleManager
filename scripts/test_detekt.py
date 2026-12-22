"""Integration tests for the pinned scanner, using temporary Git repositories."""

import json
import os
import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

SCANNER = Path(__file__).with_name("detekt.py").resolve()
DEFECT = "class Key { override fun equals(other: Any?) = this === other }\n"


class DetektPilot(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        self.git("init", "--quiet")

    def git(self, *args):
        subprocess.run(["git", *args], cwd=self.root, check=True)

    def source(self, path, text=DEFECT):
        file = self.root / path
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text(text, encoding="utf-8")
        return file

    def scan(self, expected, *args, scanner=SCANNER, **env):
        result = subprocess.run(
            [sys.executable, scanner, *args],
            env={**os.environ, **env},
            cwd=self.root,
            check=False,
            capture_output=True,
            text=True,
        )
        self.assertEqual(result.returncode, expected, result.stdout + result.stderr)
        report = json.loads((self.root / "build/reports/detekt.json").read_text())
        self.assertIn(report["status"], result.stdout + result.stderr)
        return report

    def test_defect_points_to_its_source_and_clears_after_fix(self):
        path = "testing/hud-client/src/commonMain/kotlin/Key.kt"
        source = self.source(path)
        (finding,) = self.scan(1)["findings"]
        self.assertEqual(finding["path"], path)
        self.assertEqual(finding["line"], 1)
        self.assertEqual(finding["rule"], "EqualsWithHashCodeExist")
        self.assertEqual(source.read_text(), DEFECT)
        source.write_text("class Key\n", encoding="utf-8")
        self.assertEqual(self.scan(0)["findings"], [])

    def test_scans_maintained_sources_without_ktlint_or_generated_outputs(self):
        roots = [
            "apps/bukkit-plugin/src/main",
            "apps/bukkit-plugin/src/test",
            "minecraft/core/src/main",
            "minecraft/core/src/test",
            "minecraft/core/src/jvmMain",
            "minecraft/core/src/jvmTest",
            "testing/hud-client/src/commonMain",
            "testing/hud-client/src/commonTest",
            "testing/hud-client/src/jsMain",
            "testing/hud-client/src/jsTest",
            "testing/hud-paper/src/shared",
            "build-logic/src/main",
        ]
        for root in roots:
            self.source(f"{root}/kotlin/Key.kt", DEFECT.rstrip() + " " * 150 + "\n")
        self.source("apps/bukkit-plugin/build/generated/Generated.kt")
        self.source("testing/hud-simulation/src/legacy/Template.kt")
        self.source("build.gradle.kts")
        report = self.scan(1)
        self.assertEqual(report["mode"], "light")
        self.assertEqual(report["sources"], {root: 1 for root in roots})
        self.assertCountEqual(
            [issue["path"] for issue in report["findings"]],
            [f"{root}/kotlin/Key.kt" for root in roots],
        )

    def test_analysis_without_active_rules_cannot_reuse_clean_report(self):
        self.source("apps/app/src/main/kotlin/Foo.kt", "class Foo\n")
        self.assertEqual(self.scan(0)["findings"], [])
        scanner = shutil.copy(SCANNER, self.root / "detekt.py")
        scanner.with_suffix(".yml").write_text("config:\n  validation: true\n")
        result = self.scan(2, scanner=scanner)
        self.assertEqual(result["status"], "unavailable")
        self.assertIn("probe", result["error"])

    def test_a_rule_skipped_for_missing_types_is_unavailable(self):
        self.source("apps/app/src/main/kotlin/Foo.kt", "class Foo\n")
        scanner = shutil.copy(SCANNER, self.root / "detekt.py")
        config = SCANNER.with_suffix(".yml").read_text()
        scanner.with_suffix(".yml").write_text(
            config
            + "standard-library:\n  active: true\n  MissingUseCall:\n    active: true\n"
        )
        result = self.scan(2, scanner=scanner)
        self.assertIn("MissingUseCall", result["error"])

    def test_rejects_an_unverified_scanner(self):
        self.source("modules/api/src/test/kotlin/Key.kt")
        jar = self.source("wrong.jar", "wrong")
        result = self.scan(2, DETEKT_JAR=str(jar))
        self.assertIn("SHA-256", result["error"])

    def test_compares_revisions_and_keeps_unrelated_local_edits_out(self):
        path = "modules/api/src/main/kotlin/Keys.kt"
        self.source(path, "// original API\n" + DEFECT)
        self.git("add", ".")
        self.git(
            "-c",
            "user.email=test@example.org",
            "-c",
            "user.name=Test",
            "commit",
            "-qm",
            "base",
        )
        destination = "platforms/bukkit/api/src/main/kotlin/Keys.kt"
        self.git("rm", "-q", path)
        self.source(destination, "// original API\n" + DEFECT + DEFECT.replace("Key", "Second"))
        self.git("add", ".")
        self.git(
            "-c",
            "user.email=test@example.org",
            "-c",
            "user.name=Test",
            "commit",
            "-qm",
            "change",
        )
        self.source("modules/api/src/main/kotlin/Unrelated.kt")
        args = ("--candidate", "HEAD")
        report = self.scan(1, *args, "--base", "HEAD^")
        self.assertEqual(
            [(i["line"], i["status"]) for i in report["findings"]],
            [(2, "existing"), (3, "new")],
        )
        self.assertEqual(self.scan(0, *args, "--base", "HEAD")["status"], "existing")
        self.assertEqual(
            self.scan(2, *args, "--base", "missing")["status"], "unavailable"
        )


if __name__ == "__main__":
    unittest.main()
