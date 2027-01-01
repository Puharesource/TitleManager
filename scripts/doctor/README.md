# TitleManager Doctor

Run from the root with Git, Python 3.11+, JDK 25, Node 26 and Bun 1.5.0.
Install the [pinned native tools and website dependencies](native.md).
The [detekt pilot](../../docs/detekt.md) downloads and verifies its CLI on first use.

## Prepare a PR or draft

Ordinary commits, pushes and ready-to-commit handoffs trigger no automatic
cleanup. Immediately before opening, choose the actual target and fetch its history.
For example, with a release branch and all proposed work committed, run the following.

```sh
git fetch origin
target=refs/remotes/origin/release/3
python3 scripts/doctor/scope.py --target "$target"
```

Check the merge base, net changes across all commits and writable lists. A
restored file should be absent. Stop on protected paths or an unexpected scope.
If a tag and branch share a name, use the full branch ref as above. For pending
work, repeat the same [explicit selections](#preview-pending-work) on both commands.

```sh
python3 scripts/doctor/main.py fix --target "$target"
```

Fix records the proposed diff as `before.patch` in a private
temporary directory, runs one pass on eligible files and shows the resulting
`after.patch`, even if a formatter fails. The printed directory contains both
patches, which may include sensitive content. Review them locally. Fix never
stages changes. Resolve outstanding diagnostics manually and commit the intended
result before final verification.

```sh
python3 scripts/doctor/main.py check --target "$target"
```

Use `runtime` below for runtime PRs. Verify again after any changes to the candidate.
CI and subsequent PR updates use read-only checks. Do not repeat automatic fixes.
You can explicitly request a scoped fix at other times. The same target and
path protections apply. The [initial cleanup](../../docs/cleanup/README.md)
is complete and the manifest-based cleanup mode has been retired.
For an early read-only check, `--include` works with pending work too. Use a
separate clean checkout when unrelated edits could affect the build.

All verification modes run `./gradlew check` for compilation and tests,
Spotless for selected Kotlin files, [native checks](native.md) for affected
files and consumers, and detekt across maintained source sets. CI also runs
the packaging, browser and schema jobs. For read-only repository-wide formatting checks
and native analysis use `python3 scripts/doctor/main.py deep --target "$target"`.
Shared inputs can broaden checks without expanding write access.

Exit 0 means the selected checks passed. Read `build/reports/detekt.json` for
new and existing findings. Doctor counts existing findings outside the changed
files separately. Fix new findings. Investigate other failures, including
pre-existing violations of required checks. Exit 1 signals a blocker and exit 2
signals unavailable evidence, an invalid scope or invocation. Stop on either.
Never waive a failed check, lower a threshold or refresh a baseline automatically.

## Runtime PRs

Follow the [performance requirements](../../docs/agents/performance.md)
to collect CPU, memory and Standard reports from the clean target tip and
final candidate. Save the shuffled benchmark order in `order.txt` alongside
the twelve JSON files, one run name per line, e.g. `candidate-3` without
the extension. Supply each alternating Standard pair in run order, target first.

```sh
python3 scripts/doctor/main.py runtime --target "$target" --reports "$reports" \
    --standard "$target1" "$candidate1" --standard "$target2" "$candidate2"
```

Doctor checks revisions, required measurements and both comparison tools.
It never starts Paper or accepts the EULA. Only run Standard separately with
the operator's EULA acceptance. Preserve run logs and report conditions, order,
uncertainty and before/after results in PR Evidence. For non-runtime PRs
explain the exemption and include the full check result.

### Skyhaven in 3.0.0

For the 3.0.0 branch against main `f1930c97`, run two alternating Standard
pairs against main and two more against `f9612d121e8c83bc90319e91dcb33e13f8be23ef`,
the last candidate before the compatibility work. Use the command with
`--matched-control` and `--matched-standard` below, with that full SHA as the control.
Keep the original main observations. Main shipped a different HUD with different
client assertions. Only the Skyhaven pairs measure the compatibility change
under identical conditions.

Doctor requires those exact ancestors, independent candidate runs and the same
host, server, probes and fixtures throughout. It checks each revision's generated
files, scripts and launcher against Git before comparing Skyhaven with the
unchanged Standard comparator. The CPU and memory checks still compare main
and HEAD. Add `--matched-reports "$skyhaven_reports"` with six control runs as
`target-1.json` through `target-6.json`, the same six candidate files and
their shuffled order in `order.txt`. Doctor checks the Skyhaven configuration
digest, requires identical candidate reports and runs the same comparator to
enforce relative limits on the new defaults. Retain both tables and the full
run order in PR Evidence.

### Standard across the #800 filename migration

Use the ordinary command whenever the target and candidate have matching
workloads. For [the filename migration](../../docs/performance/candidate.md#standard-paper)
only, keep both original pairs and create the documented control in a disposable
checkout. Restore the two testing directories from the **final candidate**.
Record the full control commit ID. Run two more alternating pairs against that
same candidate and retain the original reports unchanged.

```sh
python3 scripts/doctor/main.py runtime --target "$target" --reports "$reports" \
    --standard "$target1" "$candidate1" --standard "$target2" "$candidate2" \
    --matched-control "$control" \
    --matched-standard "$control1" "$candidate3" \
    --matched-standard "$control2" "$candidate4"
```

Doctor requires the target to be an ancestor of HEAD and the control's sole
parent. It reconstructs the expected control from the target and HEAD in memory
and compares every tracked path, mode and blob. The only permitted changes are
the documented client and load test copies, build wiring, and filename edits.
It verifies the generated defaults, scripts, launcher, settings and fixtures
against Git, checks the old and new names map to identical file contents, and
requires consistent conditions and independent candidate runs across both series.
The original runs remain observations. The unchanged Standard comparator must
pass for both matched pairs. The HUD comparison still uses the original target
and HEAD. A change to HEAD requires fresh candidate measurements.

## Preview pending work

Check out the proposed head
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
    --include testing/load-test/src/Old.kt --include testing/load-test/src/New.kt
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
- `web_writable` lists eligible website sources for the native formatter.
  The HUD simulation's `src/legacy` templates contain substitution tokens and
  stay outside Kotlin formatting.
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

Run `python3 scripts/doctor/test_scope.py`, `python3 scripts/doctor/test_native.py`
and `python3 scripts/doctor/test_doctor.py` to exercise the CLI in disposable
directories. The runtime tests use archived measurements as fixtures.
