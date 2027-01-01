"""Render listing copy without a release, credentials or marketplace requests."""

import argparse
import re
import subprocess
from pathlib import Path

from marketplace_api import require
from marketplaces import (
    GUIDE,
    PLATFORMS,
    compatibility,
    minecraft_range,
    server_evidence,
    verified_builds,
)
from release_notes import bbcode

SOURCE = "docs/marketplace/listing.md"
ASSETS = (
    "banner.png",
    "title.gif",
    "sidebar.gif",
    "actionbar.gif",
    "boss-bar.gif",
    "tab-list.gif",
)
IMAGE = re.compile(r"^!\[([^\]]+)\]\(media/([\w.-]+)\)$", re.MULTILINE)


def local(path):
    return Path(path).read_text(encoding="utf-8")


def description(read=local):
    properties = read("gradle.properties")
    lower, upper = minecraft_range(properties)
    java = re.search(r"^titleManagerPluginJava=(\d+)$", properties, re.MULTILINE)
    if not server_evidence(properties):
        java = re.search(
            r"^\s*jvmToolchain\((\d+)\)",
            read("apps/bukkit-plugin/build.gradle.kts"),
            re.MULTILINE,
        )
    require(java, "Cannot identify the plugin Java requirement.")
    license_name = " ".join(read("LICENSE.md").split())
    require(
        license_name.startswith("Apache License Version 2.0,"),
        "Review the new license before preparing listings.",
    )
    values = {
        "platforms": ", ".join(PLATFORMS[:-1]) + " and " + PLATFORMS[-1],
        "minecraft": f"{lower} through {upper}",
        "java": java[1],
        "license": "Apache License 2.0",
    }
    text = read(SOURCE)
    if "{{support}}" in text:
        guide = read(str(GUIDE))
        verified = verified_builds(properties, guide, read)
        if verified:
            values["platforms"] = " and ".join(verified)
            values["verified"] = "\n".join(
                f"- **Verified {name} builds on Java {runtime}** — {', '.join(versions)}."
                + (" " + launch if launch else "")
                for name, rows in verified.items()
                for (runtime, launch), versions in sorted(rows.items())
            )
        levels = list(compatibility(properties, guide).values())
        require(None not in levels, "Missing support levels.")
        require(f"on Java {java[1]} or later" in guide, "Stale Java requirement.")
        values["support"] = (
            f"{levels.count('Full')} full and {levels.count('Partial')} partial"
        )
    for key, value in values.items():
        marker = "{{" + key + "}}"
        require(marker in text, f"Missing listing field {key}.")
        text = text.replace(marker, value)
    require("{{" not in text, "Unknown listing field.")
    require(
        tuple(name for _, name in IMAGE.findall(text)) == ASSETS,
        "Unexpected listing media.",
    )
    return text


def markdown(text, media_url=None):
    if media_url:
        require(
            re.fullmatch(r"https://[\w.-]+(?:/[\w.-]+)*/?", media_url),
            "Use an HTTPS directory for approved assets.",
        )
        return text.replace("](media/", "](" + media_url.rstrip("/") + "/")
    return re.sub(r"\n{3,}", "\n\n", IMAGE.sub("", text)).lstrip()


def forum(text):
    text = re.sub(
        r"^!\[[^\]]+\]\((https://[^)]+)\)$", r"[IMG]\1[/IMG]", text, flags=re.MULTILINE
    )
    text = re.sub(r"```yaml\n(.*?)\n```", r"[CODE]\1[/CODE]", text, flags=re.DOTALL)
    return bbcode(text)


def html(text):
    return subprocess.run(
        ["bun", "-e", "console.log(Bun.markdown.html(await Bun.stdin.text()))"],
        input=text,
        capture_output=True,
        check=True,
        text=True,
    ).stdout


def render(output, media_url=None):
    source = description()
    copy = markdown(source, media_url)
    output.mkdir(parents=True, exist_ok=True)
    for site in ("modrinth", "hangar", "curseforge"):
        (output / f"{site}.md").write_text(copy, encoding="utf-8")
    forum_copy = forum(copy)
    for site in ("spigotmc", "builtbybit"):
        (output / f"{site}.bbcode.txt").write_text(forum_copy, encoding="utf-8")
    # Voxel Shop inherits the surrounding text color for unstyled links.
    voxel_copy = re.sub(
        r"(\[URL=[^\]]+\])(.+?)\[/URL\]",
        r"\1[COLOR=#4a77df][U]\2[/U][/COLOR][/URL]",
        forum_copy,
    )
    (output / "voxel-shop.bbcode.txt").write_text(voxel_copy, encoding="utf-8")
    (output / "curseforge.html").write_text(html(copy), encoding="utf-8")
    media = output / "media"
    if media.exists():
        for name in ASSETS:
            require((media / name).is_file(), f"Missing preview asset {name}")
    preview = local("docs/marketplace/preview.html").replace(
        "<!-- listing -->", html(source if media.exists() else markdown(source))
    )
    capture = output / "skyhaven/marketplace"
    if capture.is_dir():
        for name in ("frame.png", "packets.json", "evidence.txt"):
            require((capture / name).is_file(), f"Missing Showcase evidence {name}")
        preview = preview.replace(
            "<main>",
            """<details>
  <summary>Simulated Showcase · shipped settings with sample data</summary>
  <img src="skyhaven/marketplace/frame.png" alt="Welcome Title, Player list and Status Sidebar">
  <a href="skyhaven/marketplace/evidence.txt">Reproduce this frame</a> ·
  <a href="skyhaven/marketplace/packets.json">Packet stream</a>
</details>
<main>""",
        )
    (output / "index.html").write_text(preview, encoding="utf-8")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    parser.add_argument(
        "--media-url", help="HTTPS directory containing the reviewed banner and GIFs"
    )
    args = parser.parse_args()
    render(args.output, args.media_url)
