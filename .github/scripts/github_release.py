"""Read the canonical published JAR anonymously, including on site-only retries."""

import hashlib
import json
import os
import re
import subprocess
import sys
import time
from pathlib import Path
from urllib.error import HTTPError
from urllib.request import urlopen

REPO = "Puharesource/TitleManager"
GITHUB = f"https://github.com/{REPO}"


def download(url):
    # Newly published GitHub assets and raw tag data can take time to propagate.
    for attempt in range(4):
        try:
            with urlopen(url, timeout=60) as response:
                return response.read()
        except HTTPError as exc:
            if attempt == 3 or exc.code not in (404, 502, 503, 504):
                raise
            time.sleep(2**attempt)


def public_release(tag, jar_url, *, prerelease=False):
    release = json.loads(
        download(f"https://api.github.com/repos/{REPO}/releases/tags/{tag}")
    )
    if (
        release["tag_name"] != tag
        or release["draft"]
        or release["prerelease"] is not prerelease
    ):
        raise SystemExit(f"Unexpected visibility or release channel for {tag}")
    notes = (release["body"] or "").strip()
    if not notes:
        raise SystemExit(f"Missing release notes for {tag}")

    filename = jar_url.rsplit("/", 1)[1]
    checksum = download(jar_url + ".sha256").decode().strip()
    jar = download(jar_url)
    digest = hashlib.sha256(jar).hexdigest()
    if checksum != f"{digest}  {filename}":
        raise SystemExit(f"Checksum mismatch for {filename}")
    return notes, digest, jar


def stable_version(tag):
    match = re.fullmatch(r"v?(\d+)\.(\d+)\.(\d+)", tag)
    if not match:
        raise SystemExit(f"Cannot determine stable release ordering for {tag}")
    return tuple(map(int, match.groups()))


def destinations(tag, prerelease):
    sites = ["hangar"]
    outputs = {"marketplace_tag": tag}
    if tag.startswith("v3."):
        sites.extend(["modrinth", "curseforge", "voxel-shop"])
        if not prerelease:
            outputs["spigot_tag"] = tag
    return {**outputs, "destinations": json.dumps(sites)}


def release_pages():
    return json.loads(
        subprocess.check_output(
            [
                "gh",
                "api",
                "--paginate",
                "--slurp",
                f"repos/{REPO}/releases?per_page=100",
            ]
        )
    )


def finalize(tag, filename, prerelease, notes_file=Path("build/release-notes.md")):
    # The publish job serializes this comparison and the change to 'latest'.
    latest = False
    if not prerelease:
        pages = release_pages()
        current = stable_version(tag)
        latest = all(
            current > stable_version(row["tag_name"])
            for page in pages
            for row in page
            if not row["draft"] and not row["prerelease"]
        )
    subprocess.run(
        [
            "gh",
            "release",
            "edit",
            tag,
            "--draft=false",
            f"--prerelease={str(prerelease).lower()}",
            f"--latest={str(latest).lower()}",
        ],
        check=True,
    )
    url = f"{GITHUB}/releases/download/{tag}/{filename.name}"
    notes, digest, jar = public_release(tag, url, prerelease=prerelease)
    if jar != filename.read_bytes() or notes != notes_file.read_text().strip():
        raise SystemExit("Published GitHub asset or notes differ from the build.")
    print(
        f"Verified public [{filename.name}]({url}) · SHA-256 `{digest}` · latest={latest}"
    )


if __name__ == "__main__":
    tag, prerelease = sys.argv[1], sys.argv[3] == "true"
    finalize(tag, Path(sys.argv[2]), prerelease)
    with open(os.environ["GITHUB_OUTPUT"], "a") as out:
        for key, value in destinations(tag, prerelease).items():
            print(f"{key}={value}", file=out)
    if prerelease:
        print("SpigotMC skipped until stable.")
    if tag.startswith("snapshot-"):
        print("Modrinth, CurseForge and Voxel Shop skipped for snapshots.")
