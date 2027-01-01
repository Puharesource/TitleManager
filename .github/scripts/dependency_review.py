"""Review Bukkit dependencies against a target checkout or a saved inventory."""

import argparse
import hashlib
import json
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from collections import defaultdict
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from tempfile import TemporaryDirectory
from urllib.request import urlopen
from zipfile import BadZipFile, ZipFile

from distribution import comparison, snapshot


def verified_jars(root, jars):
    metadata = root / "gradle/verification-metadata.xml"
    if not metadata.is_file() or not jars:
        return None
    reviewed = {}
    for component in ET.parse(metadata).iterfind(".//{*}component"):
        coordinate = ":".join(component.attrib[k] for k in ("group", "name", "version"))
        for artifact in component.findall("{*}artifact"):
            reviewed[coordinate, artifact.attrib["name"]] = {
                node.attrib["value"] for node in artifact.findall("{*}sha256")
            }
    coverage = {}
    for (coordinate, file), actual in jars.items():
        expected = reviewed.get((coordinate, file))
        coverage[f"{coordinate} ({file})"] = (
            "Missing SHA-256"
            if not expected
            else "Match"
            if actual in expected
            else "Mismatch"
        )
    return coverage


def coverage_summary(coverage):
    if not coverage:
        return "SHA-256 coverage unavailable"
    matches = list(coverage.values()).count("Match")
    return f"{matches}/{len(coverage)} resolved JARs match reviewed SHA-256 entries."


def report_coverage(target, candidate):
    print("\n## Verification coverage")
    before = target.get("coverage") if target else None
    if target:
        print(f"- Target — {coverage_summary(before)}")
    after = candidate["coverage"]
    print(f"- Candidate — {coverage_summary(after)}")
    if not after:
        return
    for name, status in sorted(after.items()):
        if before and name in before and before[name] != status:
            print(f"- {before[name]} → {status} — {name}")
        elif status != "Match":
            print(f"- {status} — {name}")


def latest_release(artifact, offline):
    coordinate, repository = artifact
    group, name, current = coordinate.split(":", 2)
    if not repository or not repository.startswith(("file:", "https:")):
        return "Upgrade data unavailable — " + coordinate
    if offline and not repository.startswith("file:"):
        return "Upgrade data unavailable — " + coordinate + " (offline)"
    url = (
        f"{repository.rstrip('/')}/{group.replace('.', '/')}/{name}/maven-metadata.xml"
    )
    try:
        with urlopen(url, timeout=5) as response:
            metadata = ET.fromstring(response.read(2_000_000))
        versions = [
            v.text for v in metadata.findall("./versioning/versions/version") if v.text
        ]
        pattern = r"\d+(?:\.\d+)*"
        if current.endswith("-stable"):
            pattern += r"\.build\.\d+-stable"
        numeric = [v for v in versions if re.fullmatch(pattern, v)]
        if current in numeric:
            newest = max(
                numeric,
                key=lambda version: tuple(map(int, re.findall(r"\d+", version))),
            )
            return f"{coordinate} → {newest}" if newest != current else None
    except (OSError, ValueError, ET.ParseError):
        pass
    return "Upgrade data unavailable — " + coordinate


def report_upgrades(direct, offline):
    print("\n## Direct Bukkit dependency upgrades")
    if not direct:
        print("Upgrade data unavailable")
        return
    with ThreadPoolExecutor(max_workers=4) as executor:
        results = executor.map(
            lambda item: latest_release(item, offline), sorted(direct.items())
        )
        findings = [f"- {result}" for result in results if result]
    print(*(findings or ["No upgrades found among comparable releases."]), sep="\n")


def classpath_advice(root, data):
    sources = root / "apps/bukkit-plugin/src/main"
    files = [path for path in sources.rglob("*") if path.suffix in (".kt", ".java")]
    packages = set()
    for path in files:
        for name in re.findall(
            r"(?m)^\s*import\s+(?:static\s+)?([\w.]+)", path.read_text()
        ):
            while "." in name:
                name = name.rsplit(".", 1)[0]
                packages.add(name.replace(".", "/"))

    providers = defaultdict(set)
    unused = []
    for artifact in data["artifacts"]:
        coordinate = artifact["id"]
        with ZipFile(artifact["file"]) as jar:
            classes = [
                entry
                for entry in jar.namelist()
                if entry.endswith(".class")
                and not entry.startswith("META-INF/")
                and entry != "module-info.class"
            ]
        for entry in classes:
            providers[entry].add(coordinate)
        direct = (
            coordinate in data["direct"]
            or coordinate.replace("-jvm:", ":") in data["direct"]
        )
        if (
            direct
            and classes
            and not any(entry.rpartition("/")[0] in packages for entry in classes)
        ):
            unused.append(coordinate)
    duplicates = [
        f"Duplicate {entry} — {', '.join(sorted(ids))}"
        for entry, ids in providers.items()
        if len(ids) > 1
    ]
    return {
        "duplicates": sorted(duplicates),
        "unused": sorted(unused) if files else None,
    }


def report_advice(advice):
    print("\n## Bukkit compile classpath")
    if not advice:
        print("Duplicate and disuse advice unavailable")
        return
    print(*(advice["duplicates"] or ["No duplicate classes found."]), sep="\n")
    if advice["unused"] is None:
        print("Disuse advice unavailable (no sources)")
    elif advice["unused"]:
        print(
            "Check reflection, services, resources and shading before removing anything."
        )
        for coordinate in advice["unused"]:
            print(f"- Potentially unused — {coordinate} (no matching source import)")
    else:
        print("No disuse candidates found by import scan.")


def inputs(root, directory):
    advice = None
    direct = {}
    legacy = {}
    digests = {}
    jars = {}
    for record in Path(directory).glob("*.json"):
        data = json.loads(record.read_text())
        for artifact in data["artifacts"]:
            jar = Path(artifact["file"])
            if jar.suffix == ".jar":
                if jar not in digests:
                    with jar.open("rb") as stream:
                        digests[jar] = hashlib.file_digest(stream, "sha256").hexdigest()
                jars[artifact["id"], jar.name] = digests[jar]
        if data["owner"].startswith(":apps:bukkit-plugin:"):
            direct.update(data["direct"])
            if data["owner"].endswith(":compileClasspath"):
                advice = classpath_advice(root, data)
            continue
        if len(data["artifacts"]) != 1:
            legacy[data["owner"]] = {}
            continue
        artifact = data["artifacts"][0]
        jar = Path(artifact["file"])
        with ZipFile(jar) as archive:
            manifest = (
                archive.read("META-INF/MANIFEST.MF")
                if "META-INF/MANIFEST.MF" in archive.namelist()
                else b""
            )
        revision = re.search(rb"(?im)^Implementation-Version: (.+)", manifest)
        legacy[data["owner"]] = {
            "id": artifact["id"],
            "revision": revision[1].decode().strip() if revision else None,
            "repository": artifact["repository"],
            "sha256": digests[jar],
        }
    return {
        "advice": advice,
        "direct": direct,
        "legacy": legacy,
        "coverage": verified_jars(root, jars),
    }


def legacy_comparison(before, after):
    print("\n## Legacy Spigot snapshots")
    if not before or not after:
        print("Legacy comparison unavailable")
        return
    changes = []
    for owner in sorted(before.keys() | after.keys()):
        for field in ("id", "revision", "repository", "sha256"):
            values = [
                side[owner].get(field) or "unavailable" if owner in side else "absent"
                for side in (before, after)
            ]
            if values[0] != values[1] or "unavailable" in values:
                changes.append(f"| {owner} | {field} | {values[0]} | {values[1]} |")
    if changes:
        print("| Adapter or fixture | Field | Target | Candidate |")
        print("| --- | --- | --- | --- |")
        print(*changes, sep="\n")
    else:
        print(f"Legacy snapshots unchanged ({len(after)} resolutions).")


def collect(root, offline):
    command = [
        "./gradlew",
        "--quiet",
        "-I",
        Path(__file__).with_name("distribution.init.gradle").resolve(),
        ":apps:bukkit-plugin:distributionInputs",
    ]
    if offline:
        command.append("--offline")
    with TemporaryDirectory() as directory:
        command.extend(
            [
                "-I",
                Path(__file__).with_name("dependency-review.init.gradle.kts").resolve(),
                f"-PdependencyReviewDirectory={directory}",
                "dependencyReviewInputs",
            ]
        )
        subprocess.run(command, cwd=root, check=True, stdout=sys.stderr)
        graph = snapshot(root)
        return {**graph, **inputs(root, directory)}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("target", nargs="?", type=Path)
    parser.add_argument("--candidate", default=Path.cwd(), type=Path)
    parser.add_argument("--save", type=Path, help="Record a new candidate inventory")
    parser.add_argument("--offline", action="store_true")
    args = parser.parse_args()
    if not args.target and not args.save:
        parser.error("Provide a target or save a baseline with --save")
    target = None
    try:
        if args.target:
            target = (
                json.loads(args.target.read_text())
                if args.target.is_file()
                else collect(args.target, args.offline)
            )
        candidate = collect(args.candidate, args.offline)
        if args.save:
            with args.save.open("x") as output:
                json.dump(candidate, output, indent=2, sort_keys=True)
        if args.target:
            print(comparison(target, candidate))
            legacy_comparison(target.get("legacy"), candidate["legacy"])
        report_upgrades(candidate["direct"], args.offline)
        report_advice(candidate["advice"])
        report_coverage(target, candidate)
    except (
        OSError,
        ValueError,
        KeyError,
        ET.ParseError,
        BadZipFile,
        subprocess.CalledProcessError,
    ) as error:
        sys.exit(f"Dependency review unavailable ({error})")


if __name__ == "__main__":
    main()
