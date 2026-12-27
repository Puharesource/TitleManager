"""Exercise the same archive report and comparison used in PRs."""

import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile

from distribution import archive_report, comparison


class DistributionTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)

    def test_compressed_bytes_reconcile_with_the_download(self):
        jar = self.root / "example.jar"
        with ZipFile(jar, "w") as archive:
            archive.writestr("dev/tarkan/titlemanager/Main.class", b"mine")
            archive.writestr(
                "META-INF/versions/9/dev/tarkan/titlemanager/shaded/org/koin/Foo.class",
                b"third",
            )
            archive.writestr("org/sqlite/JDBC.class", b"jni")
            archive.writestr(
                "org/sqlite/native/linux/x/lib.so", b"a" * 100, ZIP_DEFLATED
            )
            archive.writestr("plugin.yml", b"hi")

        report = archive_report(jar)

        self.assertEqual(
            {
                "TitleManager": 4,
                "org.koin": 5,
                "org.sqlite": 3,
                "SQLite natives": 6,
                "Resources": 2,
            },
            report["packages"],
        )
        self.assertEqual(jar.stat().st_size, report["bytes"])
        self.assertEqual(jar.stat().st_size - 20, report["overhead"])

    def test_explains_growth_and_transitive_changes_by_scope(self):
        def fixture(version, content):
            jar = self.root / f"{version}.jar"
            with ZipFile(jar, "w") as archive:
                archive.writestr("lib/core/Lib.class", content)
            return {
                "revision": version,
                **archive_report(jar),
                "shipped": ["lib:core:1", f"lib:helper:{version}"],
                "via": {f"lib:helper:{version}": ["lib:core:1"]},
                "server": [f"paper:api:{version}"],
                "external": [],
                "test": [f"test:kit:{version}"],
            }

        before = fixture("1", b"old")
        after = fixture("2", b"more code")
        summary = comparison(before, after)

        self.assertIn("Download | 137 | 143 | +6 | +4.38%", summary)
        self.assertIn("lib.core | 3 | 9 | +6", summary)
        self.assertIn("ZIP overhead | 134 | 134 | 0", summary)
        self.assertIn("Shipped | Removed | `lib:helper:1` | `lib:core:1`", summary)
        self.assertIn("Shipped | Added | `lib:helper:2` | `lib:core:1`", summary)
        self.assertIn("Server | Added | `paper:api:2`", summary)
        self.assertIn("Test only | Removed | `test:kit:1`", summary)
        self.assertIn("Explain", summary)

    def test_small_changes_do_not_round_to_zero(self):
        graph = {
            "revision": "example",
            "shipped": ["lib:core:1"],
            "test": [],
            "server": [],
            "external": [],
        }
        jar = self.root / "example.jar"
        reports = []
        for size in (99866, 99867):
            with ZipFile(jar, "w") as archive:
                archive.writestr("lib/core/Lib.class", b"x" * size)
            reports.append({**graph, **archive_report(jar)})
        self.assertIn("100000 | 100001 | +1 | +0.001%", comparison(*reports))

    def test_ci_comparison_publishes_both_inventories_even_if_unchanged(self):
        for role in ["target", "candidate"]:
            root = self.root / role
            subprocess.run(["git", "init", "-q", root], check=True)
            subprocess.run(
                [
                    "git",
                    "-c",
                    "user.name=Tester",
                    "-c",
                    "user.email=test@example.com",
                    "commit",
                    "-qm",
                    role,
                    "--allow-empty",
                    "--no-gpg-sign",
                ],
                cwd=root,
                check=True,
            )
            jar = root / "build/release-assets/TitleManager-1.jar"
            jar.parent.mkdir(parents=True)
            with ZipFile(jar, "w") as archive:
                archive.writestr("lib/core/Lib.class", b"unchanged")
            graph = root / "build/reports/distribution.json"
            graph.parent.mkdir()
            inventory = {
                "shipped": ["lib:core:1"],
                "server": ["paper:api:1"],
                "test": ["test:kit:1"],
                "external": [],
                "via": {},
            }
            graph.write_text(json.dumps(inventory))

        result = self.compare()
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn("Download | 143 | 143 | 0 | 0.00%", result.stdout)
        self.assertIn("No dependency changes", result.stdout)
        self.assertNotIn("Explain", result.stdout)
        for role in ["target", "candidate"]:
            report = json.loads((self.root / f"reports/{role}.json").read_text())
            self.assertEqual(["lib:core:1"], report["shipped"])
            self.assertEqual(143, report["bytes"])
            self.assertIn(report["revision"], result.stdout)

        graph = self.root / "candidate/build/reports/distribution.json"
        graph.write_text(json.dumps({"shipped": []}))
        missing = self.compare()
        self.assertNotEqual(0, missing.returncode)
        self.assertIn("candidate: no shipped dependencies", missing.stderr)

    def compare(self):
        return subprocess.run(
            [
                sys.executable,
                Path(__file__).with_name("distribution.py").resolve(),
                "target",
                "candidate",
                "reports",
            ],
            cwd=self.root,
            text=True,
            check=False,
            capture_output=True,
        )


if __name__ == "__main__":
    unittest.main()
