# Preview a pull request with TitleManager Doctor

Run from the repository root with Python 3 and Git. Check out the proposed head
and supply the actual target ref or commit, fetching its history first if needed.

```sh
python3 scripts/doctor/scope.py --target origin/release/3
```

By default the preview compares the merge base to `HEAD`. To include pending
work, repeat `--include` for each exact repository-relative path. This selects
the entire current file, including staged and unstaged edits. An untracked
file or a deletion can be selected in the same way. For a pending rename,
include both names.

```sh
python3 scripts/doctor/scope.py --target origin/release/3 \
    --include apps/load-test/src/Old.kt --include apps/load-test/src/New.kt
```

Leave files with mixed intended and unrelated edits unselected until you can
separate the work. Doctor computes the proposed diff using a temporary index and
object directory. The preview leaves the worktree and staging area alone.

## Read the JSON

- `head` and `merge_base` identify the commits used. `changes` lists the net
  Git status and path for each change. Renames include `previous_path`.
- `protected` lists proposed paths with unselected local changes or index flags
  that can hide edits. Resolve these overlaps before preparing the final PR.
- `writable` lists only eligible Kotlin and Gradle Kotlin files for the
  [scoped formatter](../formatting/README.md). Deletions, rename sources,
  excluded directories, symlinks, multiply linked files and protected paths
  stay out. Recompute the preview after edits.
- `verify_projects` lists directories for additional read-only checks. It
  considers both rename paths and deletions. Shared library and Gradle inputs
  conservatively select all subprojects with a Gradle Kotlin build or npm
  manifest in the base or proposed change set. This list never grants write
  access. Keep the [full PR checks](../../docs/adr/0028-run-titlemanager-doctor-before-pull-requests.md)
  even when the list is empty.

An empty diff returns exit code 0 and an empty `changes` array. If the merge
base is unavailable or ambiguous, or a requested path cannot be selected,
the preview exits with code 2, an `error` message and an empty `writable` list.
Stop on failure. Never substitute a repository-wide file list.

Run `python3 scripts/doctor/test_scope.py` to exercise the CLI in disposable
Git repositories.
