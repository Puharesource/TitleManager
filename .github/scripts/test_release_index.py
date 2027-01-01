"""Public release metadata fixtures only. No reads from or writes to GitHub."""

import json
import unittest
from unittest.mock import patch

from github_release import GITHUB
from release_index import public_index


def release(tag, version=None):
    version = version or tag.lstrip("v")
    filename = f"TitleManager-{version}.jar"
    return {
        "tag_name": tag,
        "prerelease": "-" in version,
        "draft": False,
        "body": "Release notes",
        "published_at": "2026-01-19T13:32:00Z",
        "html_url": f"{GITHUB}/releases/tag/{tag}",
        "assets": [
            {
                "name": name,
                "state": "uploaded",
                "size": 123,
                "browser_download_url": f"{GITHUB}/releases/download/{tag}/{name}",
            }
            for name in (filename, filename + ".sha256")
        ],
    }


class PublicIndexTest(unittest.TestCase):
    def test_only_complete_public_artifacts_and_canonical_links_are_indexed(self):
        old = release("2.3.6")
        old["assets"].pop()  # Legacy JARs predate checksums.
        missing = release("v3.0.0")
        missing["assets"].pop()
        upload = release("v3.0.1")
        upload["assets"][0]["state"] = "starter"
        spoof = release("v3.0.2")
        spoof["assets"][0]["browser_download_url"] = "https://example.com/other.jar"
        pages = [
            [
                old,
                missing,
                upload,
                spoof,
                dict(release("v3.0.3"), draft=True),
                dict(release("v3.0.4"), published_at=None),
                dict(release("v3.0.5"), prerelease=True),
                dict(release("v3.0.6"), html_url="https://example.com"),
                dict(release("v3.0.7"), assets=[]),
                release("v3.0.8", "3.0.9"),
                release("v3.0.9-rc.1"),
                dict(release("v3.0.10"), body="  "),
                dict(release("v3.0.11"), published_at="invalid"),
            ]
        ]
        with patch("subprocess.check_output", return_value=json.dumps(pages)):
            self.assertEqual([row["tag"] for row in public_index()], ["2.3.6"])

    def test_snapshot_sequence_matches_installed_build_across_reruns(self):
        older = release("snapshot-fffffff", "3.0.0-SNAPSHOT")
        newer = release("snapshot-aaaaaaa", "3.0.0-SNAPSHOT")
        newer["published_at"] = "2026-01-18T13:32:00Z"
        rows = [older, newer, release("2.3.6")]

        def read(args):
            if args[0] == "gh":
                return json.dumps([rows])
            if args[:3] == ["git", "rev-list", "--count"]:
                return {
                    "refs/tags/snapshot-fffffff": "99",
                    "refs/tags/snapshot-aaaaaaa": "101",
                }[args[3]]
            raise AssertionError(args)

        with patch("subprocess.check_output", side_effect=read):
            index = public_index()
            rows.reverse()
            self.assertEqual(public_index(), index)
        self.assertEqual(
            [
                (r["tag"], r["version"], r["sequence"])
                for r in index
                if r["track"] == "snapshot"
            ],
            [
                ("snapshot-aaaaaaa", "3.0.0-SNAPSHOT", 101),
                ("snapshot-fffffff", "3.0.0-SNAPSHOT", 99),
            ],
        )

    def test_refresh_fails_closed_when_missing_stable_or_newly_verified_release(self):
        for rows, reason in [
            ([release("v3.0.0-beta.1")], "stable"),
            ([release("2.3.6")], "v3.0.0"),
            ([release("v3.0.0"), release("v3.0.0")], "Duplicate"),
        ]:
            with (
                patch("subprocess.check_output", return_value=json.dumps([rows])),
                self.assertRaisesRegex(SystemExit, reason),
            ):
                public_index("v3.0.0")

    def test_numeric_version_order_and_stable_after_one_hundred_previews(self):
        pages = [
            [release(f"v3.10.0-beta.{n}") for n in range(1, 101)],
            [
                release("v3.9.9"),
                release("v3.10.0-alpha.11"),
                release("v3.10.0"),
                release("2.3.6"),
            ],
        ]
        with patch("subprocess.check_output", return_value=json.dumps(pages)) as api:
            index = public_index()
        self.assertIn("--paginate", api.call_args.args[0])
        self.assertEqual(len(index), 104)
        self.assertEqual(
            index[0],
            {
                "tag": "v3.10.0",
                "version": "3.10.0",
                "track": "stable",
                "publishedAt": "2026-01-19T13:32:00Z",
                "downloadUrl": f"{GITHUB}/releases/download/v3.10.0/TitleManager-3.10.0.jar",
                "notesUrl": f"{GITHUB}/releases/tag/v3.10.0",
            },
        )
        self.assertEqual(index[1]["version"], "3.10.0-beta.100")
        self.assertEqual(index[101]["track"], "alpha")
        self.assertEqual(index[-1]["version"], "2.3.6")


if __name__ == "__main__":
    unittest.main()
