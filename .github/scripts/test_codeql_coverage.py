"""Exercise the coverage report using the CodeQL 2.27.7 diagnostic format."""

import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path


class ExtractionReport(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        subprocess.run(["git", "init", "-q"], cwd=self.root, check=True)

    def report(self, language, files, diagnostics):
        for file in files:
            (self.root / file).touch()
        subprocess.run(["git", "add", "."], cwd=self.root, check=True)
        invocation = {
            "executionSuccessful": True,
            "toolExecutionNotifications": [
                {
                    "descriptor": {"id": identifier},
                    "locations": [
                        {"physicalLocation": {"artifactLocation": {"uri": uri}}}
                    ],
                }
                for identifier, uri in diagnostics
            ],
        }
        sarif = {"runs": [{"invocations": [invocation]}]}
        (self.root / "results.sarif").write_text(json.dumps(sarif))
        return subprocess.run(
            [
                sys.executable,
                Path(__file__).with_name("codeql-coverage.py").resolve(),
                language,
                ".",
            ],
            cwd=self.root,
            text=True,
            capture_output=True,
            check=False,
        )

    def test_java_without_build_leaves_kotlin_unsupported(self):
        result = self.report(
            "java-kotlin",
            ["Probe.java", "Plugin.kt"],
            [
                ("java/diagnostics/successfully-extracted-files", "Probe.java"),
                (
                    "java/extractor/buildless/suggested-classpath-fetches-failed",
                    "Probe.java",
                ),
            ],
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("Java 1/1", result.stdout)
        self.assertIn("Kotlin 0/1 unsupported", result.stdout)
        self.assertIn("Java classpath incomplete", result.stdout)

    def test_baseline_alone_is_not_extraction(self):
        result = self.report(
            "java-kotlin",
            ["Probe.java"],
            [
                ("java/baseline/expected-extracted-files", "Probe.java"),
            ],
        )
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("Java 0/1 unavailable", result.stdout)

    def test_partial_web_scan_reports_separate_languages(self):
        result = self.report(
            "javascript-typescript",
            ["main.js", "hidden.js", "[page].ts"],
            [
                ("js/diagnostics/successfully-extracted-files", "main.js"),
                ("js/diagnostics/successfully-extracted-files", "%5Bpage%5D.ts"),
                ("js/diagnostics/successfully-extracted-files", "untracked.js"),
            ],
        )
        self.assertIn("JavaScript 1/2 incomplete", result.stdout)
        self.assertIn("TypeScript 1/1 extracted", result.stdout)


if __name__ == "__main__":
    unittest.main()
