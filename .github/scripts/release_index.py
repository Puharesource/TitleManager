"""Generate the shared downloads and plugin update index without publishing it."""

import json
import re
import subprocess
import sys
from datetime import datetime

from github_release import GITHUB, release_pages

NUMBERED = re.compile(r"v?(\d+\.\d+\.\d+)(?:-(alpha|beta)\.(\d+))?")
SNAPSHOT = re.compile(r"snapshot-[0-9a-f]{7,40}")
SNAPSHOT_JAR = re.compile(r"TitleManager-(\d+\.\d+\.\d+)-SNAPSHOT\.jar")
TRACKS = ("snapshot", "alpha", "beta", "stable")


def indexed_release(row):
    tag = row["tag_name"]
    if (
        row["draft"]
        or not row["published_at"]
        or row["html_url"] != f"{GITHUB}/releases/tag/{tag}"
    ):
        return None

    try:
        datetime.strptime(row["published_at"], "%Y-%m-%dT%H:%M:%SZ")
    except ValueError:
        return None

    url = f"{GITHUB}/releases/download/{tag}/"
    assets = {
        asset["name"]
        for asset in row["assets"]
        if asset["state"] == "uploaded"
        and asset["size"] > 0
        and asset["browser_download_url"] == url + asset["name"]
    }
    numbered = NUMBERED.fullmatch(tag)
    if numbered:
        base, channel, ordinal = numbered.groups()
        track = channel or "stable"
        version = tag.lstrip("v")
    elif SNAPSHOT.fullmatch(tag):
        jars = [m for name in assets if (m := SNAPSHOT_JAR.fullmatch(name))]
        if len(jars) != 1:
            return None
        base = jars[0][1]
        version = base + "-SNAPSHOT"
        track = "snapshot"
    else:
        return None

    jar = f"TitleManager-{version}.jar"
    numbers = tuple(map(int, base.split(".")))
    if (
        row["prerelease"] != (track != "stable")
        or jar not in assets
        or (
            numbers[0] >= 3
            and (jar + ".sha256" not in assets or not (row["body"] or "").strip())
        )
    ):
        return None

    entry = {
        "tag": tag,
        "version": version,
        "track": track,
        "publishedAt": row["published_at"],
        "downloadUrl": url + jar,
        "notesUrl": row["html_url"],
    }
    if track == "snapshot":
        # Each main descendant adds at least one commit. Rebuilding the same
        # revision, reordering GitHub pages or deleting a release changes nothing.
        ordinal = int(
            subprocess.check_output(["git", "rev-list", "--count", f"refs/tags/{tag}"])
        )
        entry["sequence"] = ordinal
    return (*numbers, TRACKS.index(track), int(ordinal or 0)), entry


def public_index(required_tag=""):
    pages = release_pages()
    results = [item for page in pages for row in page if (item := indexed_release(row))]
    entries = [
        entry for _, entry in sorted(results, key=lambda pair: pair[0], reverse=True)
    ]
    tags = {entry["tag"] for entry in entries}
    if not any(entry["track"] == "stable" for entry in entries):
        raise SystemExit("No stable plugin in the public index")
    if required_tag and required_tag not in tags:
        raise SystemExit(
            f"Newly verified release {required_tag} is missing from the index"
        )
    if len(tags) != len(entries):
        raise SystemExit(
            "Duplicate release on GitHub pages, retry with a fresh listing"
        )
    return entries


if __name__ == "__main__":
    if (
        subprocess.check_output(["git", "rev-parse", "--is-shallow-repository"]).strip()
        != b"false"
    ):
        raise SystemExit("A full checkout is required to number snapshots")
    print(json.dumps(public_index(sys.argv[1] if len(sys.argv) > 1 else ""), indent=2))
