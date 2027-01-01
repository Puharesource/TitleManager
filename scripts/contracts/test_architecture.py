"""Negative controls exercise the same architecture command as Gradle."""

import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from zipfile import ZipFile

from compatibility import copy_signatures, copy_sources

CHECK = Path(__file__).with_name("architecture.py").resolve()


class SignatureArchiveTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.source = Path(directory.name) / "source"
        self.archive = Path(directory.name) / "signatures"
        subprocess.run(["git", "init", "--quiet", self.source], check=True)

    def track_signature(self):
        path = Path("platforms/bukkit/api/api/api.api")
        (self.source / path).parent.mkdir(parents=True)
        (self.source / path).write_text("public class Example")
        subprocess.run(["git", "add", path], cwd=self.source, check=True)
        return path

    def test_only_checked_in_signatures_survive_a_docs_build(self):
        path = self.track_signature()
        generated = self.source / "platforms/bukkit/api/build/dokka/html/api"
        (generated / "dev.tarkan.titlemanager.bukkit.api").mkdir(parents=True)
        (generated / "unreviewed.api").write_text("generated")
        copy_signatures(self.source, self.archive)
        self.assertEqual([self.archive / path], list(self.archive.rglob("*.api")))
        self.assertEqual("public class Example", (self.archive / path).read_text())

    def test_missing_tracked_signature_stops_recording(self):
        path = self.track_signature()
        (self.source / path).unlink()
        with self.assertRaises(FileNotFoundError) as failure:
            copy_signatures(self.source, self.archive)
        self.assertEqual(self.source / path, Path(failure.exception.filename))

    def test_recording_requires_signatures(self):
        with self.assertRaisesRegex(ValueError, "No tracked API signatures"):
            copy_signatures(self.source, self.archive)


class ConsumerArchiveTest(unittest.TestCase):
    def test_original_browser_consumers_and_expected_frames_survive_an_upgrade(self):
        with tempfile.TemporaryDirectory() as directory:
            release = Path(directory) / "release"
            release.mkdir()
            for project in ("consumer", "embedded"):
                (release / project).mkdir()
            examples = (
                "engine.mts",
                "presentation.ts",
                "presentation.txt",
                "sidebar.ts",
                "sidebar.txt",
            )
            for name in examples:
                (release / name).write_text("original " + name)
            archive = Path(directory) / "archive"
            copy_sources(release, archive)
            for name in examples:
                (release / name).write_text("replacement")
                self.assertEqual("original " + name, (archive / name).read_text())


class ArchitectureTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)

    def rejected(self, message, *args):
        result = subprocess.run(
            [sys.executable, CHECK, *args],
            cwd=self.root, text=True, capture_output=True, check=False,
        )
        self.assertEqual(1, result.returncode, result.stderr)
        self.assertIn(message, result.stderr)

    def test_cycle_between_engine_libraries(self):
        self.rejected(
            "Dependency cycle",
            "--module", ":engine:color", ":engine:text",
            "--module", ":engine:text", ":engine:color",
        )

    def test_split_package_in_java_and_kotlin(self):
        for module, name in (("text", "Text.kt"), ("color", "Color.java")):
            source = self.root / "engine" / module / "src/main" / name
            source.parent.mkdir(parents=True)
            source.write_text("package dev.tarkan.titlemanager.shared;")
        self.rejected(
            "Split package dev.tarkan.titlemanager.shared",
            "--module", ":engine:color", "--module", ":engine:text",
        )

    def test_plugin_cannot_share_the_bukkit_api_package(self):
        for module in ("apps/bukkit-plugin", "platforms/bukkit/api"):
            source = self.root / module / "src/main/kotlin/Service.kt"
            source.parent.mkdir(parents=True)
            source.write_text("package dev.tarkan.titlemanager.bukkit.api")
        self.rejected(
            "Split package dev.tarkan.titlemanager.bukkit.api",
            "--module", ":platforms:bukkit:api", "--module", ":apps:bukkit-plugin",
        )

    def test_common_code_cannot_import_platform_types(self):
        source = self.root / "minecraft/platform/src/commonMain/kotlin/Player.kt"
        source.parent.mkdir(parents=True)
        source.write_text("package game\nimport org.bukkit.entity.Player as BukkitPlayer")
        self.rejected("Platform import org.bukkit.entity.Player", "--module", ":minecraft:platform")

    def test_missing_signature_evidence(self):
        (self.root / "classes").mkdir()
        self.rejected(
            "No JVM API signatures",
            "--module", ":engine:color", "--public", ":engine:color", "classes",
        )

    def test_aggregate_cannot_bundle_classes(self):
        with ZipFile(self.root / "engine.jar", "w") as archive:
            archive.writestr("Engine.class", b"")
        self.rejected(
            "Aggregate must not contain JVM classes",
            "--module", ":engine", "--public", ":engine", "engine.jar",
        )

    def test_leaked_internal_type_in_generic_return(self):
        (self.root / "Secret.java").write_text(
            "package dev.tarkan.titlemanager.internal; public class Secret {}"
        )
        (self.root / "Example.java").write_text(
            "package dev.tarkan.titlemanager; public interface Example {"
            " java.util.List<dev.tarkan.titlemanager.internal.Secret> entries(); }"
        )
        subprocess.run(
            ["javac", "-d", "classes", "Example.java", "Secret.java"], cwd=self.root, check=True,
        )
        self.rejected(
            "Internal type dev.tarkan.titlemanager.internal.Secret",
            "--module", ":engine:color", "--public", ":engine:color", "classes",
        )

    def test_experimental_type_in_stable_generic_bound(self):
        for name, declaration in {
            "ExperimentalTitleManagerApi": "@interface ExperimentalTitleManagerApi {}",
            "Preview": "@ExperimentalTitleManagerApi interface Preview {}",
            "Client": "interface Client<T extends Preview> {}",
        }.items():
            (self.root / f"{name}.java").write_text(
                f"package dev.tarkan.titlemanager; public {declaration}"
            )
        subprocess.run(
            [
                "javac",
                "-d",
                "classes",
                "ExperimentalTitleManagerApi.java",
                "Preview.java",
                "Client.java",
            ],
            cwd=self.root,
            check=True,
        )
        self.rejected(
            "Experimental type dev.tarkan.titlemanager.Preview in stable signature of dev.tarkan.titlemanager.Client",
            "--module",
            ":minecraft:platform",
            "--public",
            ":minecraft:platform",
            "classes",
        )

    def test_type_missing_from_publications(self):
        (self.root / "Missing.java").write_text(
            "package dev.tarkan.titlemanager; public interface Missing {}"
        )
        (self.root / "Client.java").write_text(
            "package dev.tarkan.titlemanager; public interface Client { Missing[] read(); }"
        )
        subprocess.run(
            ["javac", "-d", "classes", "Missing.java", "Client.java"],
            cwd=self.root,
            check=True,
        )
        (self.root / "classes/dev/tarkan/titlemanager/Missing.class").unlink()
        self.rejected(
            "Unpublished type dev.tarkan.titlemanager.Missing in stable signature of dev.tarkan.titlemanager.Client",
            "--module",
            ":minecraft:platform",
            "--public",
            ":minecraft:platform",
            "classes",
        )

    def test_public_library_must_not_depend_on_private_project(self):
        self.rejected(
            "Unpublished dependency :engine:private",
            "--module", ":engine:color", ":engine:private",
            "--module", ":engine:private",
            "--public", ":engine:color", "classes",
        )

    def test_engine_cannot_call_minecraft(self):
        self.rejected(
            "Forbidden dependency :engine:color -> :minecraft:text",
            "--module", ":engine:color", ":minecraft:text",
            "--module", ":minecraft:text",
        )


if __name__ == "__main__":
    unittest.main()
