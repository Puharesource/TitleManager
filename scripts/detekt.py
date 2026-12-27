"""Run TitleManager's read-only Kotlin inspection pilot from the repository root."""

import argparse
import hashlib
import io
import json
import os
import shutil
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET
import zipfile
from collections import Counter
from pathlib import Path
from urllib.request import urlopen

VERSION = "2.0.0-alpha.8"
JAR = f"detekt-cli-{VERSION}-all.jar"
URL = f"https://repo.maven.apache.org/maven2/dev/detekt/detekt-cli/{VERSION}/{JAR}"
SHA256 = "ccd64e300167dea08270c51b67d5aee0cf1d5f89b1be9f03da8a9dfd4f7dcc4c"
SOURCES = ":(glob)**/src/*/kotlin/**/*.kt"
CONFIG = Path(__file__).with_suffix(".yml").resolve()
REPORT = Path("build/reports/detekt.json")


def verified_jar():
    cache = (
        Path(os.environ.get("XDG_CACHE_HOME", Path.home() / ".cache")) / "titlemanager"
    )
    jar = Path(os.environ.get("DETEKT_JAR", cache / JAR))
    if "DETEKT_JAR" not in os.environ and not jar.exists():
        cache.mkdir(parents=True, exist_ok=True)
        with tempfile.TemporaryDirectory(dir=cache) as directory:
            download = Path(directory) / JAR
            with urlopen(URL, timeout=60) as response, download.open("wb") as target:
                shutil.copyfileobj(response, target)
            verify(download)
            download.replace(jar)
    else:
        verify(jar)
    return jar


def verify(jar):
    with jar.open("rb") as stream:
        if hashlib.file_digest(stream, "sha256").hexdigest() != SHA256:
            raise ValueError(f"SHA-256 mismatch for {jar}")


def resolve(revision):
    if revision is None:
        return None
    return subprocess.check_output(
        ["git", "rev-parse", "--verify", "--end-of-options", revision + "^{tree}"],
        text=True,
    ).strip()


def snapshot(root, tree):
    if tree:
        data = subprocess.check_output(
            ["git", "archive", "--format=zip", tree, "--", SOURCES]
        )
        with zipfile.ZipFile(io.BytesIO(data)) as archive:
            archive.extractall(root)
    else:
        paths = subprocess.check_output(
            [
                "git",
                "ls-files",
                "-z",
                "--cached",
                "--others",
                "--exclude-standard",
                "--",
                SOURCES,
            ]
        )
        for path in os.fsdecode(paths).split("\0"):
            if not path or not Path(path).exists():
                continue
            if Path(path).is_symlink():
                raise ValueError(f"Refusing source symlink {path}")
            target = root / path
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(path, target)
    sources = Counter(
        path.relative_to(root).as_posix().partition("/kotlin/")[0]
        for path in root.rglob("*.kt")
    )
    if not sources:
        raise ValueError("No maintained Kotlin sources")
    return sources


def scan(jar, root, report):
    probe = root / "DetektProbe.kt"
    probe.write_text(
        "class DetektProbe { override fun equals(other: Any?) = this === other }\n"
    )
    process = subprocess.run(
        [
            "java",
            "-jar",
            jar,
            "--config",
            CONFIG,
            "--analysis-mode",
            "light",
            "--base-path",
            root,
            "--input",
            root,
            "--report",
            f"checkstyle:{report}",
            "--debug",
        ],
        check=False,
        capture_output=True,
        text=True,
    )
    # This CLI exits 2 for findings. Even an otherwise clean scan must find the probe.
    log = process.stdout + process.stderr
    if process.returncode not in (0, 2):
        raise ValueError(f"detekt failed ({process.returncode}) {log}")
    for line in log.splitlines():
        if line.startswith("The rule '") and "requires type resolution" in line:
            raise ValueError(line)
    detected = False
    findings = []
    for file in ET.parse(report).findall("file"):
        for error in file.findall("error"):
            if file.attrib["name"] == probe.name:
                detected |= error.attrib["source"] == "detekt.EqualsWithHashCodeExist"
                continue
            findings.append(
                {
                    "path": file.attrib["name"],
                    "rule": error.attrib["source"].removeprefix("detekt."),
                    "line": int(error.attrib["line"]),
                    "column": int(error.attrib["column"]),
                    "message": error.attrib["message"],
                }
            )
    if not detected:
        raise ValueError("detekt failed to identify the analysis probe")
    return findings


def renames(base, candidate):
    diff = subprocess.check_output(
        [
            "git", "diff", "--name-status", "-z", "--find-renames", "--diff-filter=R",
            base, *([candidate] if candidate else []), "--", SOURCES,
        ]
    )
    fields = iter(os.fsdecode(diff).split("\0")[:-1])
    return {old: new for _, old, new in zip(fields, fields, fields)}


def fingerprint(root, issue, moves):
    source = (root / issue["path"]).read_text(encoding="utf-8").splitlines()
    return (
        moves.get(issue["path"], issue["path"]),
        issue["rule"],
        issue["message"],
        source[issue["line"] - 1].strip(),
    )


def analyze(base, candidate):
    base, candidate = resolve(base), resolve(candidate)
    jar = verified_jar()
    with tempfile.TemporaryDirectory() as directory:
        temp = Path(directory)
        prior = Counter()
        if base:
            previous = temp / "base"
            snapshot(previous, base)
            moves = renames(base, candidate)
            for issue in scan(jar, previous, temp / "base.xml"):
                prior[fingerprint(previous, issue, moves)] += 1
        root = temp / "candidate"
        sources = snapshot(root, candidate)
        findings = scan(jar, root, temp / "candidate.xml")
        status = "clean"
        for issue in findings:
            key = fingerprint(root, issue, {})
            if prior[key]:
                prior[key] -= 1
                issue["status"] = "existing"
                if status == "clean":
                    status = "existing"
            else:
                issue["status"] = "new" if base else "unclassified"
                status = "findings"
    return {
        "status": status,
        "version": VERSION,
        "mode": "light",
        "baseTree": base,
        "candidateTree": candidate,
        "sources": sources,
        "findings": findings,
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--base", help="explicit merge base against which to classify new findings"
    )
    parser.add_argument(
        "--candidate", help="Git revision or tree to inspect (default: working tree)"
    )
    args = parser.parse_args()
    REPORT.parent.mkdir(parents=True, exist_ok=True)
    REPORT.unlink(missing_ok=True)
    try:
        result = analyze(args.base, args.candidate)
        counts = Counter(issue["status"] for issue in result["findings"])
        print(
            f"detekt {VERSION} light (type-aware analysis unavailable), {result['status']}. "
            f"{sum(result['sources'].values())} sources, {counts['existing']} existing, "
            f"{counts['new']} new, {counts['unclassified']} unclassified. See {REPORT}"
        )
        for issue in result["findings"]:
            if issue["status"] != "existing":
                print(
                    f"{issue['path']}:{issue['line']}:{issue['column']} "
                    f"[{issue['rule']}] {issue['message']}"
                )
    except (
        OSError,
        ValueError,
        ET.ParseError,
        KeyError,
        zipfile.BadZipFile,
        IndexError,
        subprocess.CalledProcessError,
    ) as error:
        print(f"detekt unavailable: {error}", file=sys.stderr)
        result = {"status": "unavailable", "error": str(error)}
    REPORT.write_text(json.dumps(result, indent=2) + "\n")
    return {"clean": 0, "existing": 0, "findings": 1, "unavailable": 2}[
        result["status"]
    ]


if __name__ == "__main__":
    raise SystemExit(main())
