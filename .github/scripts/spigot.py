"""Prepare a manual SpigotMC update for a public stable release."""

import argparse
import re
from pathlib import Path

from github_release import GITHUB, REPO, download, public_release
from listings import description, forum, local, markdown
from release_notes import bbcode, entry

RESOURCE = "https://www.spigotmc.org/resources/titlemanager.1049/"


def release_asset(tag):
    if not re.fullmatch(r"v3\.[0-9]+\.[0-9]+", tag):
        raise SystemExit("SpigotMC requires a stable v3.x.y tag")
    version = tag[1:]
    filename = f"TitleManager-{version}.jar"
    jar_url = f"{GITHUB}/releases/download/{tag}/{filename}"
    return version, filename, jar_url


def prepare(tag, output, preview=False):
    version, filename, jar_url = release_asset(tag)
    if preview:
        notes = entry(Path("CHANGELOG.md").read_text(encoding="utf-8"), version)
        read = local
        digest = None
        jar = None
    else:
        notes, digest, jar = public_release(tag, jar_url)

        def read(path):
            return download(
                f"https://raw.githubusercontent.com/{REPO}/{tag}/{path}"
            ).decode()

    fields = {
        "version": version,
        "update-title": f"TitleManager {version}",
        "update-body": bbcode(notes),
        "download-url": jar_url,
    }
    status = (
        "Offline preview. Do not submit."
        if preview
        else "Prepared for manual submission. Nothing was posted."
    )
    checklist = f"""{status}

1. Sign in as the owner of {RESOURCE} and check the version history. Stop if {version} or a newer version is already listed.
2. Review the description and compatibility fields. Update the existing resource if needed.
3. Open Post Resource Update. Check that Version String shows the expected previous release.
4. Upload {filename} directly to SpigotMC if it fits the resource's upload limit. Use the direct download URL only if the file is too large.
5. Enter Version String and Update Title. Choose Use BB Code Editor for the message. Preview and check the attachment before clicking Save Update.
6. Check the public download against the release checksum."""
    if digest:
        checklist += f"\n\nSHA-256  {digest}"
    files = {
        **fields,
        "description": forum(
            markdown(
                description(read),
                None
                if preview
                else f"https://raw.githubusercontent.com/{REPO}/{tag}/docs/marketplace/media",
            )
        ),
        "checklist": checklist,
    }
    output.mkdir(parents=True, exist_ok=True)
    if jar is not None:
        (output / filename).write_bytes(jar)
        (output / (filename + ".sha256")).write_text(
            f"{digest}  {filename}\n", encoding="utf-8"
        )
    for name, value in files.items():
        (output / f"{name}.txt").write_text(value + "\n", encoding="utf-8")

    summary = f"## [SpigotMC resource 1049]({RESOURCE})\n\n### Manual submission\n\n{checklist}\n"
    for name, value in fields.items():
        # Indented code blocks keep release notes literal in the Actions summary.
        block = "\n".join("    " + line for line in value.splitlines())
        label = (
            "Fallback direct download URL"
            if name == "download-url"
            else name.replace("-", " ").capitalize()
        )
        summary += f"\n### {label}\n\n{block}\n"
    return summary


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("tag")
    parser.add_argument("output", type=Path)
    parser.add_argument("--preview", action="store_true", help="Use local files only")
    args = parser.parse_args()
    print(prepare(args.tag, args.output, args.preview))
