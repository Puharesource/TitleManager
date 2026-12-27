# Kotlin inspections with detekt

Run the [read-only pilot](../scripts/detekt.py) from the repository root with Git, Python 3.11+ and JDK 25 on `PATH`. The first run downloads detekt CLI 2.0.0-alpha.8 from Maven Central into `$XDG_CACHE_HOME/titlemanager` (default `~/.cache/titlemanager`). For offline use, point `DETEKT_JAR` at the same `-all.jar`. Every run checks the pinned SHA-256 before launching Java. No analysis dependency enters the Gradle build or plugin.

```sh
python3 scripts/test_detekt.py
python3 scripts/detekt.py
```

The second command includes pending edits and non-ignored untracked sources. It exits 1 on **any** finding because it has no comparison revision. For a committed PR, set `target` to its actual fetched target ref and inspect the complete candidate without unrelated local edits.

```sh
base=$(git merge-base "$target" HEAD) &&
  python3 scripts/detekt.py --base "$base" --candidate HEAD
```

Both arguments accept a Git commit or tree. Omit `--candidate` only if all local changes belong in the comparison. The script runs both snapshots with the same current [rules](../scripts/detekt.yml). Read `build/reports/detekt.json` for the tree IDs, source counts by directory, rule names, messages and locations including existing findings.

| Exit | Report status | Meaning |
| --- | --- | --- |
| 0 | `clean` or `existing` | No findings or only matches from the comparison tree. |
| 1 | `findings` | At least one new finding, or findings without a base (`unclassified`). |
| 2 | `unavailable` | Missing inputs, broken analysis or incomplete evidence. Resolve this before relying on the scan. |

A temporary source with `equals` but no `hashCode` must trigger `EqualsWithHashCodeExist` on each scan. A missing probe, skipped type-dependent rule or missing report fails the check. The probe never enters the checkout or the published findings. The tests also seed actual source directories in a disposable repository and confirm the defect clears after repair.

Each match consumes one occurrence with the same path, rule, message and trimmed source line. A line-number shift preserves a match. Git-detected renames map each original path to one destination. Copies, undetected moves and edits to the diagnostic line can surface old issues as new. Identical occurrences in one file are interchangeable, so review the diff alongside the report. There is no stored baseline.

## Coverage and rule review

On `4154eea5` (Gradle 9.9.4, Kotlin plugin 2.5.0, Temurin 25.0.5.1), the pilot inspected **472 Kotlin files in 45 directories**. It selects `**/src/*/kotlin/**/*.kt`, including JVM production and test sources, build logic, shared Paper sources, core's remapped common sources (`src/main` and `src/test`), its JVM and JS source sets and HUD client's common and JS source sets. The three HUD simulation `src/legacy` templates contain substitution tokens. Their generated copies, other build outputs and Kotlin scripts are out of scope. Keep formatting with ktlint.

| Area | Pilot result and follow-up |
| --- | --- |
| Correctness | No equality, range, loop jump, postfix or throw-from-finally findings. Six `SwallowedException` findings translate failures to command or parser errors. Review whether to retain causes while preserving the user-facing messages. |
| Coroutines | No `GlobalCoroutineUsage` findings. The syntactic rule cannot verify cancellation propagation or dispatcher ownership. |
| Complexity | 73 `CyclomaticComplexMethod` findings at the default limit of 14. Review production paths such as `MotionPlan.kt` (83) separately from test helpers such as `ConfigurationHelp.kt` (127). |
| Ignored results and lifecycle | Keep compiler diagnostics, including the two [unused results](tooling-review.md#recommended-tool-set) in `CoroutineScopeManager.run`, visible. Check cancellation and closure of owned resources with [lifecycle tests](adr/0023-scope-resources-to-their-owners.md). |

**Type-aware coverage is unavailable for every source set in this pilot.** Light mode has no compiler classpath and cannot establish successful compilation. Keep `./gradlew check` as a separate requirement. A full-mode JVM trial combining core common and JVM sources with Kotlin stdlib 2.5.0 and coroutines 1.11.0 detected seeded `IgnoredReturnValue`, `MissingUseCall` and `SleepInsteadOfDelay` findings while also emitting compiler errors for `expect` and `actual` declarations. Discard that run as project evidence. Before enabling those rules or `SuspendFunSwallowedCancellation`, verify the compiler inputs and diagnostics for each individual compilation and repeat the defect probes.
