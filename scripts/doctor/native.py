"""Run native checks from the repository root with explicit repository paths."""

import argparse
import json
import os
import subprocess
import sys
from pathlib import Path


def require_tool(name):
    version = {
        "actionlint": ("-version", "1.7.12"),
        "shellcheck": ("--version", "version: 0.12.0"),
        "ruff": ("--version", "ruff 0.17.8"),
    }
    option, expected = version[name]
    output = subprocess.check_output([name, option], text=True)
    if expected not in output.splitlines():
        raise ValueError(f"{name} requires {expected}, found {output.strip()}")


def maintained(paths):
    rules = Path(__file__).resolve().parents[1] / "formatting/excluded-directories.txt"
    excluded = set(rules.read_text().splitlines()) - {".agents"}
    lock = Path("skills-lock.json")
    skills = json.loads(lock.read_text())["skills"] if lock.exists() else {}
    for path in paths:
        if path.is_absolute() or ".." in path.parts:
            raise ValueError(f"Expected repository path: {path}")
        if (
            path.parts[:2] == (".agents", "skills")
            and len(path.parts) > 2
            and path.parts[2] in skills
        ):
            continue
        if (
            excluded.isdisjoint(path.parts[:-1])
            and path.is_file()
            and path.resolve() == path.absolute()
        ):
            yield path


def web_source(path):
    return (
        path.parts[:1] == ("website",)
        and path.parts[1:2] not in {("public",), (".astro",), ("test-results",)}
        and path.name != "releases.json"
        and not path.name.endswith("-lock.json")
        and path.suffix in {".ts", ".mts", ".js", ".mjs", ".astro", ".css", ".json"}
        and "\\" not in str(path)
        and path.is_file()
        and path.stat().st_nlink == 1
    )


def run(command, *, cwd=None, tools=()):
    print(f"Checking {cwd or command[0]}...", flush=True)
    try:
        for tool in tools:
            require_tool(tool)
        if cwd == "website" and not Path("website/node_modules/.bin/vp").is_file():
            raise ValueError("Run bun install --frozen-lockfile in website")
        result = subprocess.run(command, cwd=cwd, check=False)
        if result.returncode not in (0, 1):
            raise ValueError(f"{command[0]} exited with {result.returncode}")
        return result.returncode
    except (OSError, ValueError, subprocess.CalledProcessError) as error:
        print(f"Unavailable: {error}")
        return 2


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    scope = parser.add_mutually_exclusive_group()
    scope.add_argument("--all", action="store_true", help="Check all tracked files")
    scope.add_argument(
        "--fix", action="store_true", help="Format eligible website sources only"
    )
    parser.add_argument("paths", nargs="*", type=Path)
    args = parser.parse_args()
    if args.all == bool(args.paths):
        parser.error("Provide explicit paths or --all")
    paths = args.paths
    if args.all:
        tracked = subprocess.check_output(["git", "ls-files", "-z"])
        paths = [Path(os.fsdecode(path)) for path in tracked.split(b"\0") if path]
    return scan(paths, fix=args.fix)


def scan(paths, *, fix=False):
    files = list(maintained(paths))
    if fix:
        # vp fmt accepts glob patterns. Astro routes often contain literal brackets.
        escape = str.maketrans({c: "\\" + c for c in "[]{}*?"})
        names = [
            "./" + str(path.relative_to("website")).translate(escape)
            for path in files
            if web_source(path)
        ]
        if not names:
            print("No eligible website files")
            return 0
        return run(["bun", "run", "format", *names], cwd="website")
    workflows = [
        p
        for p in files
        if p.parent == Path(".github/workflows") and p.suffix in {".yaml", ".yml"}
    ]
    shell = [p for p in files if p.suffix in {".sh", ".bash"}]
    python = [p for p in files if p.suffix == ".py"]
    results = []
    if workflows:
        results.append(
            run(
                ["actionlint", "-oneline", *workflows],
                tools=("actionlint", "shellcheck"),
            )
        )
    if shell:
        results.append(
            run(["shellcheck", "-f", "gcc", "--", *shell], tools=("shellcheck",))
        )
    if python:
        results.append(
            run(
                [
                    "ruff",
                    "check",
                    "--no-cache",
                    "--output-format=concise",
                    "--",
                    *python,
                ],
                tools=("ruff",),
            )
        )
    benchmark = {
        ".github/scripts/compare-hud.py",
        ".github/scripts/test_compare_hud.py",
        ".github/hud-limits.json",
    }
    if any(str(p) in benchmark for p in paths):
        results.append(run([sys.executable, ".github/scripts/test_compare_hud.py"]))
    if any(p.parts[:1] == ("website",) for p in paths):
        results.append(run(["bun", "run", "check"], cwd="website"))
    if any(p.parts[:2] == ("apps", "web-viewer") for p in paths):
        results.append(run(["./gradlew", "buildWebViewer", "--rerun"]))
    if not results:
        print("No applicable native checks")
    return max(results, default=0)


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (OSError, ValueError, subprocess.CalledProcessError) as error:
        print(f"Unavailable: {error}")
        raise SystemExit(2)
