"""Exercise release routing, promotion and listing edits with no live services."""

import json
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import Mock, patch

import github_release as github
import marketplace_api
import sync_listings


class ReleaseTest(unittest.TestCase):
    def context(self, ref, name):
        return subprocess.run(
            [sys.executable, ".github/scripts/derive-release-context.py"],
            env={
                **os.environ,
                "GITHUB_REF_TYPE": ref,
                "GITHUB_REF_NAME": name,
                "GITHUB_SHA": "abcdef01234567",
            },
            check=False,
            capture_output=True,
            text=True,
        )

    def test_channels_and_destinations(self):
        for ref, name, channel in [
            ("branch", "main", "Snapshot"),
            ("tag", "v3.1.0-alpha.2", "Alpha"),
            ("tag", "v3.1.0-beta.1", "Beta"),
            ("tag", "v3.1.0", "Release"),
        ]:
            with self.subTest(name=name):
                result = self.context(ref, name)
                self.assertEqual(result.returncode, 0, result.stderr)
                fields = dict(row.split("=", 1) for row in result.stdout.splitlines())
                self.assertNotIn("hangar_version", fields)
                self.assertEqual(fields["channel"], channel)
                self.assertEqual(
                    fields["prerelease"], "false" if channel == "Release" else "true"
                )
                tag = "snapshot-abcdef0" if ref == "branch" else name
                self.assertEqual(fields["release_tag"], tag)
                plan = github.destinations(tag, fields["prerelease"] == "true")
                self.assertEqual(
                    json.loads(plan["destinations"]),
                    ["hangar"]
                    if ref == "branch"
                    else ["hangar", "modrinth", "curseforge", "voxel-shop"],
                )
                self.assertEqual(
                    plan.get("spigot_tag"), name if channel == "Release" else None
                )
        for ref, name in [
            ("branch", "topic"),
            ("tag", "3.1.0"),
            ("tag", "v3.0.0-rc.2"),
            ("tag", "v3.2"),
        ]:
            self.assertNotEqual(self.context(ref, name).returncode, 0)

    def test_publish_checks_all_pages_and_does_not_promote_older_releases(self):
        pages = [
            [{"tag_name": "2.3.6", "draft": False, "prerelease": False}],
            [
                {"tag_name": "v3.9.9", "draft": False, "prerelease": False},
                {"tag_name": "v4.0.0", "draft": True, "prerelease": False},
                {"tag_name": "v4.0.0-beta.1", "draft": False, "prerelease": True},
            ],
        ]
        with (
            tempfile.TemporaryDirectory() as tmp,
            patch("subprocess.check_output", return_value=json.dumps(pages)) as read,
            patch("subprocess.run") as edit,
            patch.object(
                github, "public_release", return_value=("Notes", "digest", b"jar")
            ) as public,
        ):
            jar = Path(tmp) / "plugin.jar"
            jar.write_bytes(b"jar")
            notes = Path(tmp) / "notes"
            notes.write_text("Notes")
            for tag, pre, latest in [
                ("v3.0.0", False, "false"),
                ("v3.10.0", False, "true"),
                ("v3.11.0-alpha.2", True, "false"),
            ]:
                github.finalize(tag, jar, pre, notes)
                self.assertEqual(
                    edit.call_args.args[0],
                    [
                        "gh",
                        "release",
                        "edit",
                        tag,
                        "--draft=false",
                        f"--prerelease={str(pre).lower()}",
                        f"--latest={latest}",
                    ],
                )
                self.assertEqual(public.call_args.args[0], tag)
            self.assertEqual(read.call_count, 2)
            self.assertIn("--paginate", read.call_args.args[0])
            jar.write_bytes(b"other")
            with self.assertRaisesRegex(SystemExit, "differ"):
                github.finalize("v3.11.0", jar, False, notes)


class ListingSyncTest(unittest.TestCase):
    def test_sync_writes_only_the_description_and_skips_identical_copy(self):
        for site, project, field, path in [
            ("modrinth", "AVDMhFDU", "body", "/v2/project/AVDMhFDU"),
            (
                "hangar",
                "TitleManager",
                "content",
                "/api/v1/pages/editmain/TitleManager",
            ),
        ]:
            with self.subTest(site=site):
                self.check_site(site, project, field, path)

    def check_site(self, site, project, field, path):
        env = {
            "PROJECT_ID": project,
            "SITE_TOKEN": "secret",
            "MEDIA_URL": "https://example.org/media",
        }
        edits = []
        client = Mock()
        response = client.getresponse.return_value

        def handle(method, route, body, headers):
            response.status = 200
            current = edits[-1] if edits else "Old copy"
            if route.startswith("/api/v1/authenticate?"):
                response.read.return_value = b'{"token":"session"}'
            elif method == "GET":
                self.assertIn(
                    route,
                    ["/api/v1/pages/main/TitleManager", "/v2/project/AVDMhFDU"],
                )
                response.read.return_value = (
                    json.dumps({"id": project, "body": current})
                    if site == "modrinth"
                    else current
                ).encode()
            else:
                self.assertEqual((method, route), ("PATCH", path))
                self.assertEqual(
                    headers["Authorization"],
                    "secret" if site == "modrinth" else "HangarAuth session",
                )
                self.assertEqual(list(json.loads(body)), [field])
                edits.append(json.loads(body)[field])
                response.status = 204
                response.read.return_value = b""

        client.request.side_effect = handle
        with patch.object(marketplace_api, "HTTPSConnection", return_value=client):
            self.assertIn("Updated", sync_listings.sync(site, env))
            self.assertIn("Skipped", sync_listings.sync(site, env))
            self.assertEqual(len(edits), 1)
            self.assertIn("https://example.org/media/title.gif", edits[0])
            self.assertNotIn("/releases/", edits[0])

    def test_manual_sites_and_missing_credentials_never_write(self):
        with patch.object(marketplace_api, "HTTPSConnection") as client:
            for site in ("modrinth", "hangar", "curseforge", "voxel-shop", "spigotmc"):
                with self.assertRaises(SystemExit):
                    sync_listings.sync(site, {})
            client.assert_not_called()


if __name__ == "__main__":
    unittest.main()
