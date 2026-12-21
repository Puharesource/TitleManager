"""TitleManager Doctor. Run from the repository root."""

import argparse
import json
import os
import subprocess
import sys
import tempfile
from pathlib import Path

sys.dont_write_bytecode = True
import evidence
import native
import scope

HERE = Path(__file__).resolve().parent


def run(*command):
    print("+", *command[:6], "..." if len(command) > 6 else "", flush=True)
    subprocess.run(command, check=True)


def native_checks(paths, *, fix=False):
    status = native.scan([Path(path) for path in paths], fix=fix)
    if status:
        raise subprocess.CalledProcessError(status, "native checks")


def spotless(paths, *, fix):
    if not paths:
        return
    with tempfile.TemporaryDirectory() as directory:
        manifest = Path(directory) / "scope"
        manifest.write_bytes(b"".join(name.encode() + b"\0" for name in paths))
        task = "spotlessApply" if fix else "spotlessCheck"
        run("./gradlew", "-p", "scripts/formatting", task, f"-PformatFiles={manifest}")


def fix(base, head, selected, kotlin, web):
    directory = Path(tempfile.mkdtemp(prefix="doctor-"))
    print(f"Diffs: {directory}", flush=True)

    def record(name, pending):
        patch = scope.proposed_diff(base, head, pending, patch=True)
        (directory / name).write_bytes(os.fsencode(patch))
        return patch

    record("before.patch", selected)
    try:
        spotless(kotlin, fix=True)
        if web:
            native_checks(web, fix=True)
    finally:
        patch = record("after.patch", selected.union(kotlin, web))
        print(os.fsencode(patch).decode("utf-8", errors="backslashreplace"))
        print(
            "Review the resulting diff, commit intended changes and verify read-only."
        )


def initial_cleanup(args):
    paths = set(args.files_from.read_text().split("\0")) - {""}
    tracked = set(scope.git("ls-tree", "-r", "--name-only", "-z", "HEAD").split("\0"))
    unsafe = (paths - tracked) | (paths & scope.unselected(set(args.include)))
    if not paths or unsafe:
        raise ValueError(
            f"Expected clean tracked paths in manifest, rejected {sorted(unsafe)}"
        )
    fix(
        "HEAD",
        "HEAD",
        set(args.include) & paths,
        scope.kotlin(paths),
        scope.web_sources(paths),
    )


def inspect_kotlin(plan, selected):
    command = [sys.executable, HERE.parent / "detekt.py", "--base", plan["merge_base"]]
    if not selected:
        command.extend(["--candidate", plan["head"]])
    run(*command)
    report = json.loads(Path("build/reports/detekt.json").read_text())
    changed = {c["path"] for c in plan["changes"]}
    unrelated = sum(f["path"] not in changed for f in report["findings"])
    print(f"Existing findings outside changed files: {unrelated}", flush=True)


def verify(plan, selected, args):
    pending = scope.unselected(selected)
    if pending:
        raise ValueError(
            f"Unselected work would affect verification: {sorted(pending)}"
        )
    paths = {c["path"] for c in plan["changes"]}
    paths.update(c["previous_path"] for c in plan["changes"] if "previous_path" in c)
    paths.update(plan["verify_projects"])
    kotlin = plan["writable"]
    if args.mode == "deep":
        paths.update(
            scope.git(
                "ls-files", "-z", "--cached", "--others", "--exclude-standard"
            ).split("\0")[:-1]
        )
        kotlin = scope.kotlin(paths)

    result = 0

    def check(operation, *args, **kwargs):
        nonlocal result
        try:
            operation(*args, **kwargs)
        except subprocess.CalledProcessError as error:
            status = 1 if error.returncode == 1 else 2
            result = max(result, status)
            print("Blocker:" if status == 1 else "Unavailable:", error, flush=True)
        except (OSError, ValueError, KeyError) as error:
            result = 2
            print("Unavailable:", error, flush=True)

    check(run, "./gradlew", "check")
    check(spotless, kotlin, fix=False)
    if paths:
        check(native_checks, sorted(paths))
    check(inspect_kotlin, plan, selected)
    if args.mode == "runtime":
        revisions = {"target": plan["target"], "candidate": plan["head"]}
        evidence.validate_hud(args.reports, revisions)
        evidence.validate_standard(args.standard, revisions)
        check(
            run,
            sys.executable,
            HERE.parents[1] / ".github/scripts/compare-hud.py",
            args.reports,
            HERE.parents[1] / ".github/hud-limits.json",
            "--require-shipped",
        )
        for pair in args.standard:
            check(
                run,
                sys.executable,
                HERE.parents[1] / "apps/load-test/compare_standard.py",
                *pair,
            )
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    modes = parser.add_subparsers(dest="mode", required=True)
    initial = modes.add_parser("initial-cleanup")
    initial.add_argument("--files-from", type=Path, required=True)
    initial.add_argument("--include", action="append", default=[])
    for mode in ("fix", "check", "deep"):
        normal = modes.add_parser(mode)
        normal.add_argument("--target", required=True)
        normal.add_argument("--include", action="append", default=[])
    runtime = modes.add_parser("runtime")
    runtime.add_argument("--target", required=True)
    runtime.add_argument("--reports", type=Path, required=True)
    runtime.add_argument(
        "--standard",
        nargs=2,
        type=Path,
        action="append",
        required=True,
        metavar=("TARGET", "CANDIDATE"),
    )
    args = parser.parse_args()
    if scope.git("rev-parse", "--show-prefix") != "\n":
        raise ValueError("Run Doctor from the repository root")
    if args.mode == "initial-cleanup":
        return initial_cleanup(args)
    selected = set(getattr(args, "include", []))
    plan = scope.preview(args.target, selected)
    if plan["protected"]:
        raise ValueError(f"Protected local edits: {plan['protected']}")
    if args.mode != "fix":
        return verify(plan, selected, args)
    fix(
        plan["merge_base"],
        plan["head"],
        selected,
        plan["writable"],
        plan["web_writable"],
    )


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (
        OSError,
        ValueError,
        KeyError,
        TypeError,
        subprocess.CalledProcessError,
    ) as error:
        status = (
            1
            if isinstance(error, subprocess.CalledProcessError)
            and error.returncode == 1
            else 2
        )
        print("Blocker:" if status == 1 else "Unavailable:", error, file=sys.stderr)
        raise SystemExit(status)
