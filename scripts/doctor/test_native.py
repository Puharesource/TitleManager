"""Public native scanner CLI, run with the pinned tools on PATH."""

import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

SCANNER = Path(__file__).with_name("native.py").resolve()


class NativeTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)

    def scan(self, *args, status=0, **env):
        result = subprocess.run(
            [sys.executable, SCANNER, *args],
            cwd=self.root,
            env={**os.environ, **env},
            stdout=subprocess.PIPE,
            stderr=subprocess.STDOUT,
            text=True,
            check=False,
        )
        self.assertEqual(status, result.returncode, result.stdout)
        return result.stdout

    def test_python(self):
        path = self.root / "probe with spaces.py"
        path.write_text("print(unknown)\n")
        report = self.scan(path.name, status=1)
        self.assertIn("probe with spaces.py:1:7: F821", report)
        self.assertEqual("print(unknown)\n", path.read_text())
        path.write_text("print('ok')\n")
        self.scan(path.name)

    def test_shell_and_workflow(self):
        workflow = Path(".github/workflows/ci.yml")
        (self.root / workflow.parent).mkdir(parents=True)
        good = "on: push\njobs:\n  check:\n    runs-on: ubuntu-latest\n    steps:\n      - run: echo ok\n"
        (self.root / workflow).write_text(good.replace("runs-on", "runs-in"))
        script = self.root / "probe.sh"
        script.write_text("#!/bin/sh\necho $1\n")
        report = self.scan(workflow, script.name, status=1)
        self.assertIn(".github/workflows/ci.yml:4:", report)
        self.assertIn("probe.sh:2:", report)
        self.assertIn("SC2086", report)
        script.write_text('#!/bin/sh\necho "$1"\n')
        (self.root / workflow).write_text(good)
        self.scan(workflow, script.name)

    def test_missing_tool_is_unavailable(self):
        (self.root / "probe.py").write_text("print('ok')\n")
        report = self.scan("probe.py", status=2, PATH="")
        self.assertIn("Unavailable", report)
        self.assertIn("ruff", report)

    def test_all_excludes_locked_skills_and_fixtures(self):
        (self.root / "skills-lock.json").write_text('{"skills":{"wizard":{}}}')
        for folder in ("fixtures", "vendor", ".agents/skills/wizard", "generated"):
            (self.root / folder).mkdir(parents=True)
            (self.root / folder / "broken.py").write_text("print(unknown)\n")
        script = self.root / ".agents/skills/custom/local.py"
        script.parent.mkdir()
        script.write_text("print(unknown)\n")
        for args in (["init", "-q"], ["add", "."]):
            subprocess.run(["git", *args], cwd=self.root, check=True)
        report = self.scan("--all", status=1)
        self.assertIn("local.py:1:7: F821", report)
        self.assertNotIn("broken.py", report)

    def test_website_failed_template_extraction(self):
        site = self.root / "website"
        (site / "src").mkdir(parents=True)
        (site / "src/probe.astro").write_text("---\nconst x = {\n")
        source = SCANNER.parents[2] / "website"
        (site / "node_modules").symlink_to(
            source / "node_modules", target_is_directory=True
        )
        (site / "lint-templates.ts").write_bytes(
            (source / "lint-templates.ts").read_bytes()
        )
        (site / "package.json").write_text(
            '{"scripts":{"check":"bun lint-templates.ts"}}'
        )
        report = self.scan("website/src/probe.astro", status=1)
        self.assertIn("Unable to parse src/probe.astro", report)

    def test_scoped_web_formatting(self):
        site = self.root / "website"
        site.mkdir()
        source = SCANNER.parents[2] / "website"
        (site / "node_modules").symlink_to(
            source / "node_modules", target_is_directory=True
        )
        for file in ("package.json", "vite.config.ts", "lint-templates.config.ts"):
            (site / file).write_bytes((source / file).read_bytes())
        protected = (
            "src/x.ts",
            "src/generated/output.ts",
            "src/releases.json",
            "public/input.js",
            "vendor/legacy.js",
            "src/fixtures/probe.ts",
            "README.md",
            "bun.lock",
            "shrinkwrap-lock.json",
            "src/translations.yml",
        )
        literal = "src/[x].ts"
        other = "src/other-file.ts"
        for name in (*protected, literal, other):
            (site / name).parent.mkdir(exist_ok=True, parents=True)
            (site / name).write_text("const x={ a:1 }   \n")
        subprocess.run(["git", "init", "-q"], cwd=self.root, check=True)
        subprocess.run(["git", "add", "website/src"], cwd=self.root, check=True)
        self.scan("--fix", "--all", status=2)
        self.assertEqual("const x={ a:1 }   \n", (site / literal).read_text())
        args = [
            "--fix",
            "--",
            *("website/" + path for path in (*protected[1:], literal, other)),
        ]
        for _ in range(2):
            self.scan(*args)
            self.assertEqual("const x = { a: 1 }\n", (site / literal).read_text())
            self.assertEqual("const x = { a: 1 }\n", (site / other).read_text())
            for name in protected:
                self.assertEqual(
                    "const x={ a:1 }   \n", (site / name).read_text(), name
                )

    def test_viewer_deletion_needs_a_build(self):
        report = self.scan("apps/web-viewer/src/removed.ts", status=2)
        self.assertIn("gradlew", report)

    def test_comparison_tooling_runs_its_tests(self):
        script = self.root / ".github/scripts/compare-hud.py"
        script.parent.mkdir(parents=True)
        script.write_text("print('ok')\n")
        script.with_name("test_compare_hud.py").write_text(
            "raise AssertionError('bad comparison')\n"
        )
        report = self.scan(".github/scripts/compare-hud.py", status=1)
        self.assertIn("bad comparison", report)

    def test_irrelevant_scope_is_explicit(self):
        report = self.scan("README.md", PATH="")
        self.assertIn("No applicable native checks", report)


if __name__ == "__main__":
    unittest.main()
