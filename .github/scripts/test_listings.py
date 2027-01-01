"""Check that changing listing copy needs neither a published release nor an upload."""

import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

import listings
import spigot


class ListingTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.output = Path(temp.name)

    def test_text_only_drafts_and_manual_handoff(self):
        with patch("github_release.urlopen", side_effect=AssertionError):
            listings.render(self.output)
            spigot.prepare("v3.0.0", self.output / "manual", preview=True)

        bbcode = self.output / "spigotmc.bbcode.txt"
        self.assertEqual(
            bbcode.read_text().strip(),
            (self.output / "manual/description.txt").read_text().strip(),
        )
        for path in self.output.glob("*.*"):
            with self.subTest(path=path):
                text = path.read_text()
                self.assertNotIn("media/", text)
                self.assertNotIn("/releases/", text)
                self.assertNotIn("{{", text)
                self.assertIn("Apache License 2.0", text)
                self.assertIn("Spigot and Paper", text)
                self.assertNotIn("Bukkit, Spigot", text)
                self.assertIn("/docs/commands/", text)
                self.assertIn("/docs/placeholderapi/", text)
                self.assertIn("/developers/getting-started/", text)
                self.assertIn("/developers/api/", text)
                self.assertNotRegex(
                    text, r"(?i)TitleManager [0-9]|[23]\.x|/migration/|maven|gradle"
                )
                self.assertIn("%{online}", text)
                self.assertIn("/tm reload", text)
                if path.suffix == ".txt":
                    self.assertEqual(text.count("[CODE]"), 1)
                    self.assertIn("[URL=https://", text)
                    self.assertNotIn("`", text)

    def test_compatibility_copy_distinguishes_selector_support_from_live_checks(self):
        text = listings.description()
        self.assertIn("1.8 through 26.3", text)
        self.assertIn("Java 11 or later", text)
        self.assertIn("68 full", text)
        self.assertIn("7 partial", text)
        self.assertIn("live server", text)
        self.assertIn("Verified Spigot builds", text)
        self.assertIn("Verified Paper builds", text)
        self.assertIn("patched JAR directly", text)
        self.assertIn("external classpath", text)
        self.assertIn("1.20.1, 1.20.2, 1.20.4", text)

    def test_only_voxel_shop_styles_link_labels(self):
        listings.render(self.output)
        voxel = (self.output / "voxel-shop.bbcode.txt").read_text()
        plain = (self.output / "spigotmc.bbcode.txt").read_text()
        self.assertIn("[COLOR=#4a77df][U]Playground[/U][/COLOR]", voxel)
        self.assertEqual(voxel.count("[COLOR=#4a77df][U]"), plain.count("[URL="))
        self.assertEqual(
            voxel.replace("[COLOR=#4a77df][U]", "").replace("[/U][/COLOR]", ""),
            plain,
        )
        self.assertEqual((self.output / "builtbybit.bbcode.txt").read_text(), plain)

    def test_hosted_art_and_local_review(self):
        media = self.output / "media"
        media.mkdir()
        with self.assertRaises(SystemExit):
            listings.render(self.output)
        for name in listings.ASSETS:
            (media / name).touch()
        base = "https://cdn.example.org/titlemanager/"
        listings.render(self.output, base)
        for name in listings.ASSETS:
            url = base + name
            for site in ("modrinth", "hangar", "curseforge"):
                self.assertIn(f"]({url})", (self.output / f"{site}.md").read_text())
            for site in ("spigotmc", "voxel-shop", "builtbybit"):
                self.assertIn(
                    f"[IMG]{url}[/IMG]",
                    (self.output / f"{site}.bbcode.txt").read_text(),
                )
            self.assertIn(f'src="{url}"', (self.output / "curseforge.html").read_text())
            self.assertIn(
                f'src="media/{name}"', (self.output / "index.html").read_text()
            )

    def test_shipped_capture_and_packet_evidence_stay_in_the_local_preview(self):
        capture = self.output / "skyhaven/marketplace"
        capture.mkdir(parents=True)
        for name in ("frame.png", "packets.json", "evidence.txt"):
            (capture / name).touch()
        listings.render(self.output)
        for file in self.output.iterdir():
            if not file.is_file():
                continue
            text = file.read_text()
            if file.name == "index.html":
                self.assertIn("Simulated", text)
                for name in ("frame.png", "packets.json", "evidence.txt"):
                    self.assertIn("skyhaven/marketplace/" + name, text)
            else:
                self.assertNotIn("skyhaven/marketplace/", text)

    def test_missing_metadata_and_unreviewed_template_fields_stop_rendering(self):
        for file, value in (
            ("LICENSE.md", "Unknown"),
            ("gradle.properties", ""),
            (str(listings.GUIDE), ""),
            (listings.SOURCE, listings.local(listings.SOURCE) + "{{other}}"),
            (
                listings.SOURCE,
                listings.local(listings.SOURCE).replace("title.gif", "typo.gif"),
            ),
        ):
            with self.subTest(file=file), self.assertRaises(SystemExit):
                listings.description(
                    lambda path, value=value, file=file: (
                        value if path == file else listings.local(path)
                    )
                )
        with self.assertRaises(SystemExit):
            listings.markdown(listings.description(), "http://example.org/")


if __name__ == "__main__":
    unittest.main()
