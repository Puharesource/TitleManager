"""Check the package and all outbound requests with an in-memory GitHub release."""

import hashlib
import io
import json
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

import github_release
import listings
import spigot
from release_notes import entry


class ReleaseNotesTest(unittest.TestCase):
    def test_exact_channel_and_version(self):
        changelog = """## 3.0.0 (unreleased)
Upgrade from 2.x.
### Fixed
- Also includes both prerelease fixes.
## 3.0.0-beta.1 (2026-01-02)
Beta fix.
## 3.0.0-alpha.10
Alpha fix.
"""
        self.assertEqual(
            entry(changelog, "3.0.0"),
            "Upgrade from 2.x.\n### Fixed\n- Also includes both prerelease fixes.",
        )
        self.assertEqual(entry(changelog, "3.0.0-beta.1"), "Beta fix.")
        self.assertEqual(entry(changelog, "3.0.0-alpha.10"), "Alpha fix.")
        with self.assertRaises(SystemExit):
            entry(changelog, "3.0.0-alpha.1")

    def test_missing_empty_and_duplicate_entries(self):
        for body in (
            "",
            "## 3.0.0\n### Fixed\n- \n<!-- todo -->",
            "## 3.0.0\nA\n## 3.0.0\nB",
        ):
            with self.subTest(body=body), self.assertRaises(SystemExit):
                entry(body, "3.0.0")


class SpigotTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.output = Path(temp.name) / "package"
        self.release = {
            "tag_name": "v3.1.0",
            "draft": False,
            "prerelease": False,
            "body": "### Fixed\n- Keep `playerinfo.sqlite`. [Details](https://example.org/1)",
        }
        self.url = "https://github.com/Puharesource/TitleManager/releases/download/v3.1.0/TitleManager-3.1.0.jar"
        self.api = "https://api.github.com/repos/Puharesource/TitleManager/releases/tags/v3.1.0"
        self.digest = hashlib.sha256(b"published bytes").hexdigest()
        self.downloads = {
            self.url: b"published bytes",
            self.url + ".sha256": f"{self.digest}  TitleManager-3.1.0.jar\n".encode(),
        }
        base = "https://raw.githubusercontent.com/Puharesource/TitleManager/v3.1.0/"
        self.downloads.update(
            {
                base + listings.SOURCE: (
                    "Tagged copy\n\n" + listings.local(listings.SOURCE).replace("{{verified}}", "")
                ).encode(),
                base
                + "gradle.properties": b"titleManagerSupportedMinecraftVersions=1.8-1.20.4\n",
                base + "apps/bukkit-plugin/build.gradle.kts": b"jvmToolchain(21)",
                base + str(listings.GUIDE): (
                    b"## Minecraft compatibility\nTarget Minecraft 1.8 through 1.20.4 on Java 21 or later.\n\n"
                    b"| Server versions | Support |\n| --- | --- |\n"
                    b"| 1.8 | Partial |\n| 1.20.4 | Full |\n"
                ),
                base + "LICENSE.md": b"Apache License Version 2.0, January 2004",
            }
        )
        self.requests = []

        def github(url, timeout):
            self.requests.append(url)
            if url == self.api:
                return io.BytesIO(json.dumps(self.release).encode())
            return io.BytesIO(self.downloads[url])

        mock = patch.object(github_release, "urlopen", github)
        mock.start()
        self.addCleanup(mock.stop)

    def test_stable_and_retry_read_only_the_original_public_release(self):
        summary = spigot.prepare("v3.1.0", self.output)
        self.assertEqual(summary, spigot.prepare("v3.1.0", self.output))
        self.assertCountEqual(self.requests, [self.api, *self.downloads] * 2)
        jar = self.output / "TitleManager-3.1.0.jar"
        self.assertEqual(jar.read_bytes(), self.downloads[self.url])
        self.assertEqual(
            (self.output / (jar.name + ".sha256")).read_text(),
            f"{self.digest}  {jar.name}\n",
        )
        self.assertIn(f"Upload {jar.name} directly to SpigotMC", summary)
        self.assertIn("Fallback direct download URL", summary)
        files = {f.name: f.read_text().strip() for f in self.output.glob("*.txt")}
        self.assertEqual(
            set(files),
            {
                "version.txt",
                "update-title.txt",
                "update-body.txt",
                "description.txt",
                "download-url.txt",
                "checklist.txt",
            },
        )
        self.assertEqual(files["download-url.txt"], self.url)
        self.assertEqual(files["update-title.txt"], "TitleManager 3.1.0")
        self.assertEqual(files["version.txt"], "3.1.0")
        self.assertIn("Tagged copy", files["description.txt"])
        self.assertIn("1.8 through 1.20.4", files["description.txt"])
        self.assertIn("Java 21 or later", files["description.txt"])
        self.assertIn("1 full and 1 partial", files["description.txt"])
        self.assertIn("titlemanager.1049/", files["checklist.txt"])
        self.assertIn(self.digest, files["checklist.txt"])
        self.assertIn("[B]Fixed[/B]", files["update-body.txt"])
        self.assertIn(
            "[URL=https://example.org/1]Details[/URL]", files["update-body.txt"]
        )
        for value in (
            self.url,
            self.digest,
            "Nothing was posted.",
            "playerinfo.sqlite",
        ):
            self.assertIn(value, summary)

    def test_no_remote_access_for_ineligible_tags(self):
        for tag in (
            "",
            "snapshot-1234567",
            "v2.3.6",
            "v3.0.0-alpha.1",
            "v3.0.0-beta.1",
            "v3.1.0/other",
        ):
            with self.subTest(tag=tag), self.assertRaises(SystemExit):
                spigot.prepare(tag, self.output)
        self.assertEqual(self.requests, [])
        self.assertFalse(self.output.exists())

    def test_drafts_prereleases_mismatches_and_empty_notes_stop_before_download(self):
        for fields in (
            {"draft": True},
            {"prerelease": True},
            {"tag_name": "v3.2.0"},
            {"body": "  "},
        ):
            with (
                self.subTest(fields=fields),
                patch.dict(self.release, fields),
                self.assertRaises(SystemExit),
            ):
                spigot.prepare("v3.1.0", self.output)
        self.assertEqual(self.requests, [self.api] * 4)
        self.assertFalse(self.output.exists())

    def test_corrupted_jar_or_wrong_filename_stops_preparation(self):
        for changes in (
            {self.url: b"corrupted"},
            {self.url + ".sha256": f"{self.digest}  different.jar".encode()},
        ):
            with (
                self.subTest(changes=changes),
                patch.dict(self.downloads, changes),
                self.assertRaises(SystemExit),
            ):
                spigot.prepare("v3.1.0", self.output)
        self.assertFalse(self.output.exists())

    def test_offline_preview_uses_repository_files(self):
        summary = spigot.prepare("v3.0.0", self.output, preview=True)
        self.assertEqual(self.requests, [])
        self.assertIn("Do not submit", summary)
        self.assertFalse(list(self.output.glob("*.jar")))
        self.assertIn("Java", (self.output / "description.txt").read_text())


if __name__ == "__main__":
    unittest.main()
