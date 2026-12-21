"""Count tracked files with successful CodeQL extraction diagnostics."""

import argparse
import json
import subprocess
from pathlib import Path
from urllib.parse import unquote

TARGETS = {
    "actions": (
        "actions",
        {
            "Actions": [
                ".github/workflows/*.yml",
                ".github/workflows/*.yaml",
                "action.yml",
                "action.yaml",
                "*/action.yml",
                "*/action.yaml",
            ],
        },
    ),
    "python": ("py", {"Python": ["*.py"]}),
    "javascript-typescript": (
        "js",
        {
            "JavaScript": ["*.js", "*.cjs", "*.mjs", "*.jsx"],
            "TypeScript": ["*.ts", "*.tsx", "*.mts", "*.cts"],
        },
    ),
    "java-kotlin": ("java", {"Java": ["*.java"]}),
}


def tracked(patterns):
    output = subprocess.check_output(["git", "ls-files", "-z", "--", *patterns])
    return set(output.decode().split("\0")) - {""}


def diagnostics(directory):
    for report in directory.glob("*.sarif"):
        for run in json.loads(report.read_text())["runs"]:
            for invocation in run["invocations"]:
                if not invocation["executionSuccessful"]:
                    raise SystemExit(
                        "CodeQL extraction evidence unavailable: failed invocation"
                    )
                yield from invocation.get("toolExecutionNotifications", [])


def extracted_files(directory, prefix):
    for notice in diagnostics(directory):
        identifier = notice.get("descriptor", {}).get("id")
        if identifier == "java/extractor/buildless/suggested-classpath-fetches-failed":
            print(
                "- Java classpath incomplete. CodeQL could not fetch all suggested dependencies."
            )
        if identifier == f"{prefix}/diagnostics/successfully-extracted-files":
            for location in notice["locations"]:
                yield unquote(location["physicalLocation"]["artifactLocation"]["uri"])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("language", choices=TARGETS)
    parser.add_argument("directory", type=Path)
    args = parser.parse_args()
    prefix, languages = TARGETS[args.language]
    extracted = set(extracted_files(args.directory, prefix))
    unavailable = False
    for language, patterns in languages.items():
        expected = tracked(patterns)
        count = len(expected & extracted)
        status = "extracted" if count == len(expected) else "incomplete"
        if not count:
            status = "unavailable"
            unavailable = True
        print(f"- {language} {count}/{len(expected)} {status}")
    if prefix == "java":
        kotlin = tracked(["*.kt"])
        print(
            f"- Kotlin {len(kotlin & extracted)}/{len(kotlin)} unsupported in no-build mode "
            "(project 2.5.0, CodeQL supports through 2.4.2x). "
            "Gradle scripts excluded."
        )
    if prefix == "js":
        print(f"- Astro templates unsupported ({len(tracked(['*.astro']))} tracked)")
    if unavailable:
        raise SystemExit(1)


if __name__ == "__main__":
    main()
