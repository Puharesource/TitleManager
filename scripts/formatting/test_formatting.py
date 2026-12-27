"""Run the real formatter in a disposable checkout."""

import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


class FormattingTest(unittest.TestCase):
    def setUp(self):
        checkout = tempfile.TemporaryDirectory()
        self.addCleanup(checkout.cleanup)
        self.root = Path(checkout.name)
        shutil.copytree(ROOT / "gradle/wrapper", self.root / "gradle/wrapper")
        shutil.copy(ROOT / "gradlew", self.root)
        shutil.copytree(
            ROOT / "scripts/formatting",
            self.root / "scripts/formatting",
            ignore=shutil.ignore_patterns(".gradle", "build", "__pycache__"),
        )
        shutil.copy(ROOT / ".editorconfig", self.root)

    def format_files(self, task, files):
        scope = self.root / "scope"
        scope.write_bytes(b"".join(name.encode() + b"\0" for name in files))
        return subprocess.run(
            ["./gradlew", "-p", "scripts/formatting", task, f"-PformatFiles={scope}"],
            check=False,
            cwd=self.root,
            stdout=subprocess.PIPE,
            stderr=subprocess.STDOUT,
            text=True,
        )

    def test_apply_protects_unrelated_and_excluded_files(self):
        protected = [
            "generated/Generated.kt",
            "minecraft/core/vendor/Lib.kt",
            "gradle/wrapper/build.gradle.kts",
            "app/src/test/fixtures/Packet.kt",
            "build/Generated.kt",
            "node_modules/build.gradle.kts",
            "bun.lock",
            "config.yml",
            "animation.txt",
            "translation.properties",
            "README.md",
            "website/script.ts",
            "Other.kts",
        ]
        other = self.root / "Other.kt"
        original = b'val name="sample"  '
        other.write_bytes(original)
        for name in protected:
            path = self.root / name
            path.parent.mkdir(exist_ok=True, parents=True)
            path.write_bytes(original)

        for scope in (protected, []):
            result = self.format_files("spotlessApply", scope)
            self.assertEqual(result.returncode, 0, result.stdout)
            self.assertEqual(other.read_bytes(), original)
            for name in protected:
                self.assertEqual((self.root / name).read_bytes(), original, name)

    def test_unsafe_scope_fails_before_any_edits(self):
        original = b'val name="sample"'
        selected = self.root / "Sample.kt"
        selected.write_bytes(original)
        other = self.root / "Other.kt"
        other.write_bytes(original)
        (self.root / "Alias.kt").symlink_to(other)
        (self.root / "Directory.kt").mkdir()
        for unsafe in (
            "Alias.kt",
            "Directory.kt",
            str(other),
            "scripts/../Other.kt",
            "Missing.kt",
        ):
            with self.subTest(path=unsafe):
                result = self.format_files("spotlessApply", ["Sample.kt", unsafe])
                self.assertNotEqual(result.returncode, 0)
                self.assertEqual(selected.read_bytes(), original)
                self.assertEqual(other.read_bytes(), original)

    def test_scoped_check_and_fix(self):
        files = {
            "Sample.kt": b'class Sample {\r\nval message="hello"\r\n}',
            "module with spaces/build.gradle.kts": b'val name="sample"',
        }
        for name, content in files.items():
            path = self.root / name
            path.parent.mkdir(exist_ok=True)
            path.write_bytes(content)

        unrelated = self.root / "Other.kt"
        original = b"val untouched=0"
        unrelated.write_bytes(original)
        result = self.format_files("spotlessCheck", [*files, unrelated.name])
        self.assertNotEqual(result.returncode, 0)
        self.assertIn(unrelated.name, result.stdout)
        for name, content in files.items():
            self.assertIn(name, result.stdout)
            self.assertEqual((self.root / name).read_bytes(), content)

        expected = {
            "Sample.kt": b'class Sample {\n    val message = "hello"\n}\n',
            "module with spaces/build.gradle.kts": b'val name = "sample"\n',
        }
        for task in ("spotlessApply", "spotlessCheck", "spotlessApply"):
            result = self.format_files(task, files)
            self.assertEqual(result.returncode, 0, result.stdout)
            self.assertEqual(unrelated.read_bytes(), original)
            for name, content in expected.items():
                self.assertEqual((self.root / name).read_bytes(), content)


if __name__ == "__main__":
    unittest.main()
