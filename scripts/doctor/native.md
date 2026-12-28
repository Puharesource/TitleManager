# Website, Viewer and automation checks

Run from the repository root. CI and local checks use the same commands.
Use Python 3, Node 26 and Bun 1.5.0. The Viewer also requires JDK 25.

```sh
python3 -m venv build/native-tools
. build/native-tools/bin/activate
python -m pip install -r scripts/doctor/requirements.txt
(cd website && bun install --frozen-lockfile)
python scripts/doctor/test_native.py
python scripts/doctor/native.py -- .github/workflows/ci.yml scripts/test-hud-skill.sh
python scripts/doctor/native.py -- website apps/web-viewer .github/hud-limits.json
```

The [pinned packages](requirements.txt) supply actionlint 1.7.12,
ShellCheck 0.12.0 and Ruff 0.17.8. Keep the environment on `PATH` for Doctor.
The scanner checks the versions it uses, including ShellCheck for workflow
steps. The tests create disposable good and broken files, assert file and
line diagnostics, and exercise a malformed Astro template.

Pass exact repository paths after `--`. The `--all` option checks tracked files
and cannot be combined with `--fix`.
Include deletions and both sides of renames for project checks. The
`website` and `apps/web-viewer` directory names can also select those
projects when a shared dependency changes.

- Workflows, shell scripts and Python files get file-level checks. Changes
  to the HUD comparison script, tests or thresholds run the comparison suite.
- Website changes run `bun run check` with Astro, Vite+ formatting, lint,
  type checks and template analysis. The [Docs workflow](../../.github/workflows/docs.yml)
  retains the full browser tests, build and snippet verification.
- Viewer changes rerun Gradle's `buildWebViewer` against the generated
  Kotlin/JS library, including `tsc --noEmit` and Vite. Keep the existing
  Astro manual and packaged schema verification in [CI](../../.github/workflows/ci.yml).

Exit 0 means the selected checks succeeded or the scanner explicitly reported
no applicable checks. Exit 1 means a check failed. Exit 2 reports a usage
error, an unavailable tool or a scanner execution error. Treat either
nonzero result as a blocker. Build outputs go to the usual ignored directories.

Only the pre-PR or explicit cleanup pass should supply `--fix`. Pass just
the writable website paths to `python scripts/doctor/native.py --fix -- …`.
It runs the site's existing formatter on eligible code and JSON files.
It leaves Markdown, YAML, release snapshots, public assets, lockfiles,
vendored files and fixtures alone. Review the diff and rerun checks
without `--fix` on the complete verification scope.
