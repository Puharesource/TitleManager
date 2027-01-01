"""Run the review against disposable Gradle projects and a local Maven repository."""

import hashlib
import os
import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from zipfile import ZipFile


class DependencyReviewTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        self.app = self.root / "apps/bukkit-plugin"
        self.app.mkdir(parents=True)
        (self.root / "settings.gradle.kts").write_text('include(":apps:bukkit-plugin")')
        (self.root / "build.gradle.kts").write_text(
            'tasks.register("preparePluginReleaseJar")'
        )
        (self.app / "build.gradle.kts").write_text("""
            plugins { java }
            repositories { maven(rootProject.file("repo")) }
            dependencies { implementation("sample:lib:1") }
            tasks.register("shadowJar") {
                extra["includedDependencies"] = configurations.runtimeClasspath.get()
            }
        """)
        (self.root / "gradlew").symlink_to(
            Path(__file__).resolve().parents[2] / "gradlew"
        )
        self.module(
            "lib",
            "1",
            "<dependencies><dependency><groupId>sample</groupId>"
            "<artifactId>helper</artifactId><version>1</version></dependency></dependencies>",
        )
        self.module("helper", "1")
        self.release(b"abc")
        self.git("init", "-q")
        self.git(
            "-c",
            "user.name=Tester",
            "-c",
            "user.email=test@example.com",
            "commit",
            "-qm",
            "example",
            "--allow-empty",
            "--no-gpg-sign",
        )

    def git(self, *args):
        subprocess.run(["git", *args], cwd=self.root, check=True)

    def module(self, name, version, pom="", group="sample", repo="repo"):
        folder = self.root / repo / group.replace(".", "/") / name / version
        folder.mkdir(parents=True, exist_ok=True)
        (folder / f"{name}-{version}.pom").write_text(
            f"<project><modelVersion>4.0.0</modelVersion><groupId>{group}</groupId>"
            f"<artifactId>{name}</artifactId><version>{version}</version>{pom}</project>"
        )
        jar = folder / f"{name}-{version}.jar"
        with ZipFile(jar, "w") as archive:
            archive.writestr(f"{name}/Example.class", b"fixture")
        return jar

    def release(self, contents):
        jar = self.root / "build/release-assets/TitleManager-1.jar"
        jar.parent.mkdir(parents=True, exist_ok=True)
        with ZipFile(jar, "w") as archive:
            archive.writestr("lib/Example.class", contents)

    def review(self, *args):
        result = subprocess.run(
            [
                sys.executable,
                "-B",
                Path(__file__).with_name("dependency_review.py").resolve(),
                "--offline",
                *args,
            ],
            cwd=self.root,
            check=False,
            text=True,
            capture_output=True,
            env={**os.environ, "GRADLE_OPTS": "-Dorg.gradle.workers.max=2"},
        )
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        return result.stdout

    def test_compares_legacy_revision_repository_and_actual_bytes(self):
        module = "platforms/bukkit/nms/legacy/v1"
        legacy = self.root / module
        legacy.mkdir(parents=True)
        with (self.root / "settings.gradle.kts").open("a") as settings:
            settings.write(f'\ninclude(":{module.replace("/", ":")}")')
        for repo, revision in [("primary", "git-A"), ("mirror", "git-B")]:
            (legacy / "build.gradle.kts").write_text(f"""
                plugins {{ java }}
                repositories {{ maven(rootProject.file("{repo}")) }}
                dependencies {{ compileOnly("org.spigotmc:spigot:1-SNAPSHOT") }}
            """)
            jar = self.module("spigot", "1-SNAPSHOT", group="org.spigotmc", repo=repo)
            with ZipFile(jar, "a") as archive:
                archive.writestr(
                    "META-INF/MANIFEST.MF", "Implementation-Version: " + revision
                )
            if repo == "primary":
                self.review("--save", "before.json")
                self.assertIn("Legacy snapshots unchanged", self.review("before.json"))
        changed = self.review("before.json")
        self.assertIn("revision | git-A | git-B", changed)
        self.assertIn("repository | file:", changed)
        self.assertIn("/mirror/", changed)
        self.assertRegex(changed, r"sha256 \| [a-f0-9]{64} \| [a-f0-9]{64}")
        self.assertNotIn("No dependency changes.", changed)

        self.module("spigot", "1-SNAPSHOT", group="org.spigotmc", repo="mirror")
        self.review("--save", "missing.json")
        missing = self.review("missing.json")
        self.assertIn("revision | unavailable | unavailable", missing)
        self.assertNotIn("Legacy snapshots unchanged", missing)

    def test_reports_exact_jar_coverage_without_approving_exempt_modules(self):
        metadata = self.root / "gradle/verification-metadata.xml"
        metadata.parent.mkdir()
        jar = self.root / "repo/sample/lib/1/lib-1.jar"
        digest = hashlib.sha256(jar.read_bytes()).hexdigest()
        contents = f"""<verification-metadata xmlns="https://schema.gradle.org/dependency-verification">
          <configuration>
            <verify-metadata>false</verify-metadata>
            <verify-signatures>false</verify-signatures>
            <trusted-artifacts><trust group="sample" name="helper"/></trusted-artifacts>
          </configuration>
          <components>
            <component group="sample" name="lib" version="1">
              <artifact name="lib-1.jar"><sha256 value="{digest}"/></artifact>
            </component>
          </components>
        </verification-metadata>"""
        metadata.write_text(contents)
        report = self.review("--save", "candidate.json")
        self.assertIn("1/2 resolved JARs match", report)
        self.assertIn("Missing SHA-256", report)
        self.assertIn("sample:helper:1", report)
        self.assertEqual(contents, metadata.read_text())

        metadata.unlink()
        report = self.review("candidate.json")
        self.assertIn("Target — 1/2 resolved JARs match", report)
        self.assertIn("Candidate — SHA-256 coverage unavailable", report)

    def test_lists_upgrades_and_missing_metadata_separately(self):
        metadata = self.root / "repo/sample/lib/maven-metadata.xml"
        metadata.write_text("""<metadata><versioning><versions>
           <version>1</version><version>2</version><version>10</version>
           <version>11-rc1</version>
        </versions></versioning></metadata>""")
        build = self.app / "build.gradle.kts"
        original = build.read_text()
        self.assertIn("sample:lib:1 → 10", self.review("--save", "before.json"))
        self.assertEqual(original, build.read_text())
        metadata.unlink()
        report = self.review("before.json")
        self.assertIn("Upgrade data unavailable — sample:lib:1", report)
        self.assertNotIn("No upgrades", report)

    def test_identifies_duplicate_classes_and_disuse_candidates(self):
        source = self.app / "src/main/java/Example.java"
        source.parent.mkdir(parents=True)
        source.write_text("class Example {}")
        helper = self.root / "repo/sample/helper/1/helper-1.jar"
        with ZipFile(helper, "a") as archive:
            archive.writestr("lib/Example.class", b"conflict")
        report = self.review("--save", "before.json")
        self.assertIn("Potentially unused — sample:lib:1", report)
        self.assertIn(
            "Duplicate lib/Example.class — sample:helper:1, sample:lib:1", report
        )
        source.write_text("import lib.Example;")
        self.module("helper", "1")
        clean = self.review("before.json")
        self.assertIn("No duplicate classes", clean)
        self.assertNotIn("Potentially unused", clean)

    def test_compares_real_resolutions_and_downloads_across_checkouts(self):
        target = tempfile.TemporaryDirectory()
        self.addCleanup(target.cleanup)
        shutil.copytree(self.root, target.name, symlinks=True, dirs_exist_ok=True)
        unchanged = self.review(target.name)
        self.assertIn("No dependency changes on the Bukkit classpaths.", unchanged)
        self.assertIn("Legacy comparison unavailable", unchanged)
        self.assertIn("lib | 3 | 3 | 0", unchanged)
        self.module("lib", "1")
        self.release(b"longer")
        changed = self.review(target.name)
        self.assertIn("Shipped | Removed | `sample:helper:1` | `sample:lib:1`", changed)
        self.assertIn("lib | 3 | 6 | +3", changed)


if __name__ == "__main__":
    unittest.main()
