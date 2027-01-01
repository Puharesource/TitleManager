"""Measure the standalone TitleManager download and compare PR revisions."""

import argparse
import json
import re
import subprocess
from collections import Counter
from pathlib import Path
from zipfile import ZipFile


def package(path):
    path = re.sub(r"^META-INF/versions/\d+/", "", path)
    path = path.removeprefix("dev/tarkan/titlemanager/shaded/")
    if path.startswith("org/sqlite/native/"):
        return "SQLite natives"
    if path.startswith("dev/tarkan/titlemanager/"):
        return "TitleManager"
    if not path.endswith(".class"):
        return "Resources"
    parts = path.split("/")[:-1]
    depth = {"kotlin": 1, "okio": 1, "org/apache/commons": 4}
    for prefix, count in depth.items():
        if path.startswith(prefix + "/"):
            return ".".join(parts[:count])
    return ".".join(parts[:2]) or "Default package"


def archive_report(jar):
    packages = Counter()
    with ZipFile(jar) as archive:
        for entry in archive.infolist():
            if entry.compress_size:
                packages[package(entry.filename)] += entry.compress_size
    size = jar.stat().st_size
    return {
        "bytes": size,
        "packages": dict(packages),
        "overhead": size - sum(packages.values()),
    }


def size_row(label, before, after):
    delta = after - before
    if not delta:
        percent = "0.00%"
    elif not before:
        percent = "new"
    else:
        ratio = 100 * delta / before
        percent = f"{ratio:+.3g}%" if abs(ratio) < 0.01 else f"{ratio:+.2f}%"
    change = f"{delta:+}" if delta else "0"
    return f"| {label} | {before} | {after} | {change} | {percent} |"


def comparison(target, candidate):
    lines = [
        "## TitleManager Bukkit download",
        f"Target `{target['revision']}` → candidate `{candidate['revision']}`",
        "",
        "| Compressed bytes | Target | Candidate | Change | Change % |",
        "| --- | ---: | ---: | ---: | ---: |",
        size_row("Download", target["bytes"], candidate["bytes"]),
        size_row("ZIP overhead", target["overhead"], candidate["overhead"]),
    ]
    before, after = target["packages"], candidate["packages"]
    for name in sorted(before.keys() | after.keys()):
        lines.append(size_row(name, before.get(name, 0), after.get(name, 0)))

    changes = []
    for key, label in [
        ("shipped", "Shipped"),
        ("server", "Server"),
        ("external", "External"),
        ("test", "Test only"),
    ]:
        for change, source, other in [
            ("Added", candidate, target),
            ("Removed", target, candidate),
        ]:
            for dep in sorted(set(source[key]) - set(other[key])):
                via = ", ".join(f"`{p}`" for p in source["via"].get(dep, []))
                changes.append(f"| {label} | {change} | `{dep}` | {via} |")
    if changes:
        lines.extend(
            [
                "",
                "| Scope | Change | Resolved dependency | Via |",
                "| --- | --- | --- | --- |",
                *changes,
            ]
        )
    else:
        lines.extend(["", "No dependency changes on the Bukkit classpaths."])
    added = set(candidate["shipped"]) - set(target["shipped"])
    if candidate["bytes"] > target["bytes"] or added:
        lines.extend(
            ["", "Explain growth and new shipped dependencies in PR Evidence."]
        )
    return "\n".join(lines)


def snapshot(root):
    revision = subprocess.check_output(
        ["git", "rev-parse", "HEAD"], cwd=root, text=True
    ).strip()
    graph = json.loads((root / "build/reports/distribution.json").read_text())
    if not graph["shipped"]:
        raise ValueError(f"{root}: no shipped dependencies in the Shadow inventory")
    jars = list((root / "build/release-assets").glob("TitleManager-*.jar"))
    if len(jars) != 1:
        raise ValueError(f"{root}: expected one release JAR, found {jars}")
    return {**graph, **archive_report(jars[0]), "revision": revision}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("target", type=Path)
    parser.add_argument("candidate", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    target = snapshot(args.target)
    candidate = snapshot(args.candidate)
    for name, report in [("target", target), ("candidate", candidate)]:
        path = args.output / f"{name}.json"
        path.write_text(json.dumps(report, indent=2, sort_keys=True) + "\n")
    print(comparison(target, candidate))


if __name__ == "__main__":
    main()
