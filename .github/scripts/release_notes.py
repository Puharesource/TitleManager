"""Read the administrator-facing entry for one numbered release."""

import re
import sys
from pathlib import Path


def entry(changelog, version):
    entries = []
    for section in re.split(r"^## +", changelog, flags=re.MULTILINE)[1:]:
        heading, _, body = section.partition("\n")
        if re.fullmatch(rf"{re.escape(version)}(?: \([^)]+\))?", heading.strip()):
            entries.append(body.strip())

    if len(entries) != 1:
        raise SystemExit(f"Expected one changelog entry for {version}")
    notes = entries[0]
    content = re.sub(r"<!--.*?-->", "", notes, flags=re.DOTALL)
    if not any(
        re.search(r"\w", line) and not line.lstrip().startswith("#")
        for line in content.splitlines()
    ):
        raise SystemExit(f"Empty changelog entry for {version}")
    return notes


def bbcode(markdown):
    """Render the headings, links, lists and emphasis used in our release text."""
    text = re.sub(r"^#{1,6} +(.+)$", r"[B]\1[/B]", markdown, flags=re.MULTILINE)
    text = re.sub(r"^[-*] +", "• ", text, flags=re.MULTILINE)
    text = re.sub(r"\[([^\]]+)\]\((https?://[^)]+)\)", r"[URL=\2]\1[/URL]", text)
    text = re.sub(r"\*\*(.+?)\*\*", r"[B]\1[/B]", text)
    return re.sub(r"`([^`\n]+)`", r"[FONT=Courier New]\1[/FONT]", text)


if __name__ == "__main__":
    print(entry(Path("CHANGELOG.md").read_text(encoding="utf-8"), sys.argv[1]))
