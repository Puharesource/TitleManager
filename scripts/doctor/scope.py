"""Preview the net change set for a pull request without editing the checkout."""

import argparse
import json
import os
import subprocess
import sys
import tempfile
from pathlib import Path

sys.dont_write_bytecode = True
import native


def git(*args, **kwargs):
    return os.fsdecode(
        subprocess.check_output(["git", "--no-optional-locks", *args], **kwargs)
    )


def proposed_diff(base, head, selected, *, patch=False):
    output = (
        ("--binary", "--no-ext-diff", "--no-textconv")
        if patch
        else ("--name-status", "-z")
    )
    diff = ("diff", "--find-renames", *output, base)
    if not selected:
        return git(*diff, head, "--")

    # Stage exact paths in isolation. Keep even temporary blobs outside the repository.
    objects = git(
        "rev-parse", "--path-format=absolute", "--git-path", "objects"
    ).rstrip("\n")
    with tempfile.TemporaryDirectory() as tmp:
        env = dict(
            os.environ,
            GIT_INDEX_FILE=os.path.join(tmp, "index"),
            GIT_OBJECT_DIRECTORY=tmp,
            GIT_ALTERNATE_OBJECT_DIRECTORIES=objects,
        )
        git("read-tree", head, env=env)
        paths = b"".join(os.fsencode(path) + b"\0" for path in sorted(selected))
        git("update-index", "--add", "--remove", "-z", "--stdin", env=env, input=paths)
        return git(*diff, "--cached", "--", env=env)


def net_changes(diff):
    fields = iter(diff.split("\0")[:-1])
    for status in fields:
        change = {"status": status[0]}
        if status.startswith("R"):
            change["previous_path"] = next(fields)
        change["path"] = next(fields)
        yield change


def verification(base, paths):
    # Shared libraries and build inputs may affect any consumer, including web builds.
    shared = (
        "testing/hud-client/",
        "testing/hud-paper",
        "testing/platform-conformance/",
        "engine/",
        "minecraft/",
        "platforms/",
        "build-logic/",
        "gradle/",
    )
    if any(
        path.startswith(shared)
        or path.endswith(".gradle.kts")
        or path in (".editorconfig", "gradle.properties", "gradlew", "gradlew.bat")
        for path in paths
    ):
        tracked = git("ls-tree", "-r", "--name-only", "-z", base).split("\0")
        return sorted(
            {
                path.rsplit("/", 1)[0]
                for path in paths.union(tracked)
                if path.endswith(("/build.gradle.kts", "/package.json"))
            }
        )
    projects = {
        "/".join(path.split("/")[:2]) for path in paths if path.startswith(("apps/", "testing/"))
    }
    for site in ("website", "docs/site"):
        if any(path.startswith(f"{site}/") for path in paths):
            projects.add(site)
    if "apps/bukkit-plugin" in projects:
        projects.add("testing/hud-simulation")
    return sorted(projects)


def eligible(path, excluded):
    file = Path(path)
    return (
        path.endswith((".kt", ".gradle.kts"))
        # These are substitution templates. Gradle compiles their generated output.
        and not path.startswith("testing/hud-simulation/src/legacy/")
        and "\\" not in path
        and excluded.isdisjoint(file.parts[:-1])
        and file.is_file()
        and file.resolve() == file.absolute()
        and file.stat().st_nlink == 1
    )


def unselected(selected):
    status = git(
        "status", "--porcelain=v1", "--no-renames", "-z", "--untracked-files=all"
    )
    pending = {entry[3:] for entry in status.split("\0") if entry}
    if selected - pending:
        raise ValueError(f"Unknown pending paths: {sorted(selected - pending)}")
    # Git status can omit local edits on assume-unchanged and skip-worktree paths.
    index = git("ls-files", "-v", "-z")
    hidden = {entry[2:] for entry in index.split("\0") if entry and entry[0] != "H"}
    if hidden & selected:
        raise ValueError(f"Unmerged or hidden paths: {sorted(hidden & selected)}")
    pending = (pending - selected) | hidden
    return pending


def kotlin(paths):
    rules = (
        Path(__file__).resolve().parents[1] / "formatting" / "excluded-directories.txt"
    )
    excluded = set(rules.read_text(encoding="utf-8").splitlines())
    return sorted(path for path in paths if eligible(path, excluded))


def web_sources(paths):
    return sorted(
        str(p) for p in native.maintained(map(Path, paths)) if native.web_source(p)
    )


def preview(target, selected):
    if git("rev-parse", "--show-prefix") != "\n":
        raise ValueError("Run Doctor from the repository root")
    head = git("rev-parse", "--verify", "HEAD").strip()
    try:
        # rev-parse can succeed with a warning and pick a tag over a branch.
        (tip,) = git(
            "-c",
            "core.warnAmbiguousRefs=true",
            "rev-parse",
            "--verify",
            "--end-of-options",
            f"{target}^{{commit}}",
            stderr=subprocess.STDOUT,
        ).splitlines()
        (base,) = git("merge-base", "--all", tip, head).splitlines()
    except (subprocess.CalledProcessError, ValueError) as error:
        raise ValueError(
            f"Cannot establish a unique merge base with {target!r}. "
            "Fetch the target and use its full ref or commit ID."
        ) from error
    pending = unselected(selected)
    changes = list(net_changes(proposed_diff(base, head, selected)))
    paths = {change.get("previous_path", change["path"]) for change in changes}
    paths.update(change["path"] for change in changes)
    candidates = [
        c["path"] for c in changes if c["status"] != "D" and c["path"] not in pending
    ]
    return {
        "target": tip,
        "merge_base": base,
        "head": head,
        "changes": changes,
        "protected": sorted(paths & pending),
        "writable": kotlin(candidates),
        "web_writable": web_sources(candidates),
        "verify_projects": verification(base, paths),
    }


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--target", required=True, help="Actual PR target ref or commit"
    )
    parser.add_argument(
        "--include", action="append", default=[], help="Exact pending path (repeatable)"
    )
    args = parser.parse_args()
    try:
        print(json.dumps(preview(args.target, set(args.include)), indent=2))
    except (OSError, ValueError, subprocess.CalledProcessError) as error:
        print(json.dumps({"error": str(error), "writable": []}))
        raise SystemExit(2)
