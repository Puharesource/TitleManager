# TitleManager 3.0.0 tooling and dependency review

This review covers commit `4154eea5bf1e5474a3462918cf8bed8c275d2754`. Measurements come from the packaged plugin and isolated experiments. The [dependency policy](adr/0027-measure-the-cost-of-shipped-dependencies.md) and [Doctor workflow](adr/0028-run-titlemanager-doctor-before-pull-requests.md) record the decisions for 3.0.0. The scanner follow-up below records the decision from [#762](https://github.com/Puharesource/TitleManager/issues/762).

## What ships

The [Bukkit build](../apps/bukkit-plugin/build.gradle.kts) selects which dependencies enter the shaded JAR. A Gradle dependency report also includes libraries supplied by the server, so it cannot establish download size by itself.

The baseline JAR is **25,240,841 bytes (24.07 MiB)**. The following figures sum compressed ZIP entry sizes by package. They exclude ZIP headers and the central directory. Removing a dependency can also change the versions selected for other dependencies.

| Package group | MiB | Recommendation |
| --- | ---: | --- |
| SQLite JDBC including native binaries | 11.775 | Keep the driver in the standalone plugin for portable offline installation. Make persistence an optional dependency for embedding. |
| TitleManager package excluding relocated libraries | 2.719 | Track the size of code and adapters separately from third-party libraries. |
| Kotlin standard library | 1.695 | Retain and isolate it in the server distribution. Test separately compiled Kotlin consumers against the packaged JAR. |
| Coroutines | 1.380 | Keep structured cancellation and scheduling where used. Let basic colours, text and timeline evaluation work without a mandatory Flow API. |
| Apache Commons packages | 1.271 | Remove unused Imaging and narrow the Shadow inclusion rule. Keep the simulation's independent ZIP dependency. |
| Kaml, SnakeYAML KMP, Okio and URL encoder | 0.925 | The [YAML migration](yaml-evaluation.md) removed Kaml. The remaining libraries stay outside the presentation engine. |
| Adventure and other Kyori classes | 0.672 | Retain at the Minecraft boundary. Use the supported Adventure behaviour as the formatting reference. |
| Kotlin serialization | 0.592 | Keep for JSON state, configuration and validator output. Keep serialization models separate from public Definitions. |
| i18n4k, immutable collections and atomicfu | 0.511 | [Keep i18n4k for command messages](localization.md). |
| Koin | 0.390 | Replace global wiring with explicit construction as part of runtime isolation. Measure startup and reload separately. |
| JVM SnakeYAML Engine | 0.247 | The [YAML migration](yaml-evaluation.md) moved legacy files and document edits to the KMP engine. |
| SLF4J packages and bStats | 0.078 | Keep logging bindings isolated. Keep metrics in the standalone application and opt-in for embedded hosts. |

SQLite's native binaries alone account for **12,135,006 bytes**, 48.08% of the archive. They cover multiple systems. Trimming to the build machine's architecture would break portability. A separate storage artifact lets hosts omit it, but a self-contained universal plugin still pays for it. Avoid adding a download at server startup solely to shrink the release file.

### Packaging experiment

Built offline on macOS ARM64 using the Gradle 9.9.4 wrapper with the cached dependencies. The baseline command was `./gradlew --offline :apps:bukkit-plugin:dependencies --configuration runtimeClasspath :apps:bukkit-plugin:shadowJar`. Used an isolated archive of the same commit for the two edits below.

| Build | JAR bytes | Reduction from baseline | Verification |
| --- | ---: | ---: | --- |
| Current | 25,240,841 | — | Shadow build and archive checks passed |
| Remove `implementation(libs.commons.imaging)` | 24,256,896 | 3.90% | Shadow build and archive checks passed |
| Also remove `include(dependency("org.apache.commons:.*"))` | 23,636,038 | 6.36% | `./gradlew --offline :apps:bukkit-plugin:check` passed, 432 tests, zero skipped, packaged SQLite check passed |

No production import of Commons Imaging was found. Removing the direct dependency alone changes the selected Commons Lang version. The broad group rule still packages Lang through another dependency. The second experiment removed 985 archive entries. The only remaining entry whose CRC changed was `META-INF/LICENSE.txt`. Review the packaged notices when making this change. The Commons Logging bridge is still present through another group.

This is evidence for a **1,604,803-byte download reduction**. It does not establish an improvement in startup time, heap use or tick cost. The full repository check, live Paper tests and CPU and memory comparisons were outside this experiment. Apply the [runtime performance requirements](agents/performance.md) before opening a runtime PR.

### Standalone plugin after [#771](https://github.com/Puharesource/TitleManager/issues/771)

The [release comparison](#compare-the-bukkit-distribution) measured 23,640,122 bytes, down 1,604,803 bytes (6.36%) from the 25,244,925-byte parent at `d930a4e2`. Against the original `4154eea5` release the saving was 1,600,719 bytes. Intervening changes account for the 4,084-byte difference. See the [matched CPU, memory and Paper measurements](performance/commons.md) for runtime results and reproduction commands.

- Removing Imaging also removes its unbundled Commons IO 2.19.0 dependency. Maven Artifact 3.9.6 still resolves Commons Lang 3.12.0 on Paper's dependency graph. The old build shipped Lang 3.17.0, selected through Imaging. The simulation keeps its independent Commons Compress dependency.
- The nine remaining relocated Commons Logging classes come from `org.slf4j:jcl-over-slf4j:1.7.36`. All six service descriptors and every retained class match the parent byte for byte. The Imaging notice disappeared. The surviving `META-INF/LICENSE.txt` matches SLF4J 2.0.20, and both SQLite licenses are unchanged.
- MockBukkit loaded the release JAR with the optional APIs absent and with PlaceholderAPI and Vault APIs, mock plugins and a Vault economy provider present. Diagnostics reported the expected integration states, including the unsupported CombatLogX hook when present. Both runs discovered all 15 adapter factories, registered the API and opened the packaged SQLite database.

### Standalone plugin after [#810](https://github.com/Puharesource/TitleManager/issues/810)

Explicit construction per plugin instance removed Koin from the download. The release shrank from 23,961,574 to 23,433,771 bytes. See the [startup, reload, retention, CPU and Paper results](performance/composition.md), including the higher allocation observed during the live animated phase.

### Compare the Bukkit distribution

[Distribution CI](../.github/workflows/distribution.yml) builds the PR's target SHA and proposed merge with the same collector, including targets that predate the collector. The job summary reports the final release JAR, compressed package groups, ZIP overhead and changes to resolved dependencies. Download the `bukkit-distribution` artifact for both inventories with revisions and the Markdown comparison. A missing build or inventory fails the job.

To reproduce the comparison, start in the directory containing clean `target` and `candidate` checkouts at those revisions. Use the same JDK 25 installation for both. Keep just one release JAR in each checkout's `build/release-assets`.

```sh
python3 -B candidate/.github/scripts/test_distribution.py
collector="$PWD/candidate/.github/scripts/distribution.init.gradle"
for role in target candidate; do
  (cd "$role" && ./gradlew -I "$collector" :apps:bukkit-plugin:distributionInputs) || exit 1
done
python3 candidate/.github/scripts/distribution.py target candidate reports
```

Read each version change as a removal and an addition. **Via** lists immediate parents across the resolved classpaths. The inventories classify each artifact version once.

- **Shipped** lists runtime artifacts selected by Shadow, including project modules. The archive measures what remains after relocation, duplication handling and service merging.
- **Server** covers the Paper API dependency graph after excluding shipped artifacts. **External** covers the rest of the unbundled main classpaths, including optional integrations. These categories describe the build, without guaranteeing that a given server supplies every class.
- **Test only** covers versions found exclusively on test classpaths.

Package groups strip multi-release and relocation prefixes before counting. SQLite natives have a separate row. ZIP overhead is the download size minus all compressed entry sizes. Group sizes include the effects of compression and are not estimates of what deleting a library will save.

Explain growth and new shipped dependencies in PR Evidence. Start with the changed package rows and dependency parents, then inspect individual entries with `unzip -v` if needed. For example, rebuilding `4154eea5` and `862b047d` produced 25,240,841 and 25,241,682 bytes. The entire 841-byte increase came from `SqlitePlayerStorage` and its nested classes after the migration fix. Dependencies, native binaries and ZIP overhead were unchanged.

The report has no size limit yet. Before enforcing one, retain inventories from several representative releases and repeat clean builds of the same revisions to measure variation. Propose a per-distribution byte limit with measured headroom and exercise both sides of the boundary. Require a reviewed change with a reason for any increase. Never reset a budget to the latest result automatically. Assess startup, CPU, allocations, retained memory and tick costs separately under the [performance requirements](agents/performance.md).

### Dependency review

1. Remove an unused dependency before considering a replacement. For a small feature, compare an existing platform or standard-library operation, a narrow implementation and a maintained library.
2. Record the required behaviour, transitive dependencies, compressed size change, supported targets and lifetime. For hot paths compare CPU, allocations, retained memory and server tick time on the same workload. Include malformed input and fallback cases.
3. Prefer a small local implementation for a narrow, stable operation that can be tested exhaustively. Retain maintained implementations for database integrity, complex formats, Unicode and protocol handling unless equivalent correctness and a measurable benefit are demonstrated.
4. Track the final JAR size and package breakdown against the target revision in CI. Require an explanation for new shipped dependencies or unexpected growth. Establish a budget from release evidence. Avoid blanket minimization of reflection, service providers, serializers or JNI.
5. Keep Paper and Spigot server classes out of the distribution. Paper currently supplies some packaged Adventure dependencies transitively. Declare required serializers explicitly before changing Paper to compile-only. Keep Vault and PlaceholderAPI compile-only with integration tests for absence and presence.

The [catalog](../settings.gradle.kts) includes unused Okio and datetime aliases and a Kotlin bundle. Okio still arrives through YAML. Removing aliases or stale Dagger and `javax.inject` Shadow rules is build cleanup, with no demonstrated download saving. Verify the JUnit parameters dependency separately because source tests use Jupiter APIs even without parameterized tests.

## Which checks earn their place

See the [dependency review](dependency-review.md) for the JVM pilot, staged verification, update coverage and measured CodeQL extraction gaps from #770.

### Qodana

**We retired the advisory workflow, starter profile and unused Gradle plugin declaration.** The [workflow at the audited revision](https://github.com/Puharesource/TitleManager/blob/4154eea5bf1e5474a3462918cf8bed8c275d2754/.github/workflows/qodana_code_quality.yml) used action 2026.3.2 and a floating JVM Community image. Two successful jobs set project JDK 25 and then continued past the same failed Gradle import.

| Scan step | Duration | Sanity findings | Inspection findings |
| --- | ---: | ---: | ---: |
| [PR at `e6329f62`](https://github.com/Puharesource/TitleManager/actions/runs/50533554881/job/155925257086) | 4m 23s | 3 | 0 |
| [Push at `4154eea5`](https://github.com/Puharesource/TitleManager/actions/runs/50540831355/job/155948078557) | 9m 39s | 47 | 596 |

Paperweight finished the Paperclip patch but threw during `applyDevBundlePatches` for `:modules:hud-paper-json` (Paper 1.20.2). The log omits the underlying exception. Import continued without the core `kotlin-project-structure-metadata.json` needed to resolve HUD client `commonMain` and `commonTest`. The push log shows no run of `:modules:core:generateProjectStructureMetadata`. Neither job establishes coverage of these projects, even the one reporting zero inspection findings.

The push reported 201 multi-dollar interpolation suggestions, 161 positional destructuring suggestions and 114 destructured name mismatches. Other leads outside the [detekt pilot](detekt.md) included three misplaced regex anchors and two resource handling warnings. We could not establish any distinct, reliable defects from the partial import. Do not baseline these results.

#### Replacement checks

Keep `./gradlew check` in [CI](../.github/workflows/ci.yml) for compilation and tests, ktlint for formatting and the pinned detekt CLI for Kotlin source checks. Light mode cannot verify imports or replace type-aware inspections. To repeat the focused checks from #762, use JDK 25 and a disposable checkout with cached dependencies.

```sh
set -e
./gradlew --offline paperweightUserdevSetup prepareKotlinIdeaImport \
  :modules:hud-paper-json:compileKotlin \
  :modules:hud-client:compileKotlinJvm :modules:hud-client:compileKotlinJs
test -s modules/core/build/kotlinProjectStructureMetadata/kotlin-project-structure-metadata.json
python3 scripts/test_detekt.py
```

- **Unavailable project.** Changing the HUD client's core dependency to `:modules:missingCore` or the Paper JSON development bundle version to `1.20.2-unavailable-probe` separately made Gradle exit 1 during configuration. With the original inputs, all four Paperweight setups used cached artifacts, HUD client import preparation generated core metadata and all three compilations passed. This verifies the Gradle inputs. It does not reproduce the cold patch failure or certify an IDE import.
- **Defect and repair.** The [scanner tests](../scripts/test_detekt.py) add `equals` without `hashCode` to a HUD client source in a temporary repository. Detekt reported `EqualsWithHashCodeExist` (exit 1), then no findings after repair (exit 0). A disabled rule set failed the scanner probe (exit 2). Comparing `8d650a97` with `4154eea5` inspected 472 Kotlin files across 45 source directories in 10.5 seconds on macOS ARM64 with the cached CLI. It reported 79 existing findings and zero new ones.

#### Sonar

The [3.0.0 cleanup](adr/0028-run-titlemanager-doctor-before-pull-requests.md) removed the Sonar Gradle plugin and unused Kover declaration. On 2026-12-21, the checked-in workflows, GitHub checks and statuses on `main`, repository webhook hosts and Actions secret names showed no Sonar integration. The [public analysis lookup](https://sonarcloud.io/api/project_analyses/search?project=tarkan_titlemanager&ps=1) returned 404 and the organization project search required authentication. Private or external consumers remain unverified. No new Gradle scanner is needed.

### Local scanner trial

Ran read-only CLI scans with JDK 25 on a clean export of the 475 tracked Kotlin files and 35 Kotlin scripts. Used the EditorConfig below. These are counts of rule matches, including test and build code. They overlap and do not count confirmed defects.

| Trial | Result | Interpretation |
| --- | --- | --- |
| [ktlint](https://github.com/ktlint/ktlint) 1.8.0, IntelliJ style | 5,936 findings across 435 files | 1,547 wrapping and 956 call-site trailing-comma findings. Clean the repository once, then limit cleanup to each PR's changed files. |
| [detekt](https://detekt.dev/docs/introduction/compatibility/) 2.0.0-alpha.8, light mode | 2,573 findings across 408 files | 1,401 line length, 501 magic numbers and 73 complex methods. Light mode has no compiler classpath. Review high-complexity paths before making rules blocking. |

The detekt compatibility table lists the project's Gradle 9.9.4 and Kotlin 2.5.0 for this alpha. Pilot it separately with a pinned version. Verify type-aware analysis per source set before relying on it. The counts above came from these commands in a directory containing only tracked Kotlin sources, scripts and the proposed EditorConfig.

```sh
java -jar /path/to/ktlint-cli-1.8.0-all.jar --reporter=checkstyle,output=ktlint.xml
java -jar /path/to/detekt-cli-2.0.0-alpha.8-all.jar --analysis-mode light --input . --report checkstyle:detekt.xml
```

### EditorConfig proposal

Use the repository's existing indentation conventions. Preserve meaningful spaces in animation data, YAML block scalars, translations and Markdown. Exclude generated, vendored, wrapper, lockfile and packet fixture paths from automatic cleanup. Keep the existing web formatter in charge of web code.

```ini
root = true

[*]
charset = utf-8
end_of_line = lf
indent_style = space
indent_size = 2
insert_final_newline = true
trim_trailing_whitespace = true

[*.{kt,kts,java,py}]
indent_size = 4

[*.{kt,kts}]
ktlint_code_style = intellij_idea

[*.{md,mdx,txt,yml,yaml,properties}]
trim_trailing_whitespace = false

[*.{txt,properties}]
insert_final_newline = unset

[*.bat]
end_of_line = crlf
```

### Recommended tool set

| Area | Choice and rationale |
| --- | --- |
| Formatting | Use [Spotless with ktlint](https://github.com/diffplug/spotless/blob/main/plugin-gradle/README.md) for Kotlin and Gradle Kotlin scripts. Spotless can limit checks to files changed since a Git revision. Use the actual PR base and include new files locally. A direct ktlint CLI is a lighter alternative. Avoid running two formatters on a file. |
| Kotlin inspection | Start with compiler diagnostics and the detekt pilot. Let ktlint own formatting. Review correctness, lifecycle, ignored results and complexity separately. The baseline build emitted ten compatibility-adapter deprecations and two unused-result warnings in `CoroutineScopeManager.run`. Investigate those before enabling blanket warnings-as-errors. |
| API and architecture | Enable [Kotlin Gradle ABI validation](https://kotlinlang.org/docs/gradle-binary-compatibility-validation.html) for published libraries, review exported declarations explicitly and test binary and source consumers against packaged releases. Check module dependencies in Gradle. Add a separate architecture scanner only for a demonstrated gap. |
| Dependency analysis | Use Gradle dependency reports and archive inspection first. Pilot [Dependency Analysis Gradle Plugin](https://github.com/autonomousapps/dependency-analysis-gradle-plugin) on JVM projects. Check advice against reflection, service registration and shading. Its JVM analysis cannot certify JS or native consumers. |
| Updates and supply chain | Keep wrapper checksums, frozen web lockfiles and npm audit. Add automated dependency update review including Actions. Stage [Gradle verification](https://docs.gradle.org/current/userguide/dependency_verification.html) with reviewed metadata. [Locking](https://docs.gradle.org/current/userguide/dependency_locking.html) alone cannot freeze the content of legacy Spigot snapshots. |
| Security scanning | Check existing repository-level settings before adding workflows. Use CodeQL for supported languages with extraction coverage checks. The [support table](https://codeql.github.com/docs/codeql-overview/supported-languages-and-frameworks/) reviewed lists Kotlin through 2.4.2x. TitleManager uses 2.5.0. [No-build Java scans omit Kotlin](https://docs.github.com/en/code-security/reference/code-scanning/troubleshoot-analysis-errors/kotlin-detected-in-no-build). Do not count those as Kotlin coverage. |
| Existing Gradle analysis plugins | Use detekt through [Doctor](../scripts/doctor/README.md). See the [scanner follow-up](#qodana) for Qodana and [Sonar](#sonar). Add coverage reporting only for a decision it will inform. |
| Build and release | Keep Kotlin Multiplatform, Gradle wrapper, JDK toolchain resolver, Shadow packaging checks, Paperweight where NMS requires it, Dokka and the [marketplace workflow](plugin-publishing.md). [Legacy adapters](../gradle/legacy-nms.gradle.kts) share build rules and keep separate compile-only Spigot versions. Investigate Gradle 10 deprecations for project properties and task-time project access. |
| Testing | Keep Kotlin Test, Jupiter, MockK, MockBukkit, coroutine tests and schema checks scoped to tests. Retain the independent packet simulation, Netty and Commons Compress there. The Java Aspire host and Python harness remain separate from normal CI. Preserve the [Paper prerequisites](../testing/load-test/README.md). |
| Website | Keep Astro, Bun, Vite Plus formatting and linting, template checks, TypeScript, unit tests and Playwright. Run `bun run verify` in `website/` for full checks, including example validation separately as in [Docs CI](../.github/workflows/docs.yml). The manual uses Astro MDX with interactive React examples. |
| Website and schemas | Keep the website TypeScript and Vite checks. The website tests use the YAML language server to check packaged schemas and editor completions offline. |
| Automation | Consider actionlint for workflow edits, ShellCheck for shell changes and Ruff for Python helpers. Keep these out of the plugin. Run the existing comparison-rule tests for benchmark tooling. |

### Retired probes

The [command translation](localization.md) and [YAML](yaml-evaluation.md) reports preserve results and link to the original comparisons. Current checks exercise the installed commands, shared reader and packaged validator. Keep [consumer contracts](contracts.md) and [runtime measurements](agents/performance.md) separate.

The [eleven HUD Designer cases](https://github.com/Puharesource/TitleManager/blob/0afc1cbad868dd6f25bd747bef1645e0720d995a/evals/hud-designer/run.mjs) once required a reviewer to score a conversation. Automated checks cover the observable outcomes below. They cannot judge an assistant's interpretation of a logo, writing quality or conduct in a private chat.

| Former cases | Maintained checks |
| --- | --- |
| Design, visual, language | [DesignPackageTest](../testing/hud-simulation/src/test/kotlin/DesignPackageTest.kt) loads example packages and checks colours, animation and both visits. [ReplaySessionTest](../testing/hud-simulation/src/test/kotlin/ReplaySessionTest.kt) checks personalised Danish Welcomes. |
| Diagnosis, improvement | [ValidatorCliTest](../apps/bukkit-plugin/src/test/kotlin/ValidatorCliTest.kt) rechecks the Ravenhold Sidebar without Vault economy and compares the busy and calmer designs without changing rows. |
| Migration, edit | [HudDesignerMigrationTest](../apps/bukkit-plugin/src/test/kotlin/HudDesignerMigrationTest.kt) protects existing files and checks rollback. [HudDesignerEditTest](../apps/bukkit-plugin/src/test/kotlin/HudDesignerEditTest.kt) changes only the returning Title and restores the original. |
| Impossible | [HudDesignerSidebarTest](../apps/bukkit-plugin/src/test/kotlin/HudDesignerSidebarTest.kt) counts blank rows toward the 15-row limit. The packaged validator reports RGB fallback on older clients. |
| Privacy, fallback, mismatch | [Release archive tests](../website/scripts/hud-chat.test.mjs) check redaction, matching builds and unverified drafts. DesignPackageTest rejects private state files in design archives. |

```sh
./gradlew :apps:bukkit-plugin:test --tests 'HudDesigner*Test' --tests ValidatorCliTest \
    :testing:hud-simulation:test --tests DesignPackageTest --tests 'ReplaySessionTest.Ravnborg*'
```

[CI](../.github/workflows/ci.yml) also runs the release archive tests against the generated HUD Designer files.

## TitleManager Doctor

Give developers and agents one repository-owned command backed by pinned tools. A thin skill should describe when to use it. CI and local use should run the same checks. Keep policy and executable logic in the repository so the checks also work without an agent.

Run the one-time cleanup across all maintained sources before the architecture refactor. Keep formatting changes reviewable separately from manual fixes. After that, the only automatic fix trigger is preparation to open a PR. No commit hooks or per-commit cleanup.

| Mode | Scope and behaviour |
| --- | --- |
| Check | Verify without edits. For PRs use the complete PR diff. For manual checks respect the requested scope. Resolve affected projects and directly relevant tests. Report empty scope explicitly. |
| Fix | Before opening a PR, record the starting diff, format only changed files belonging to the PR, inspect the resulting diff and rerun Check. Never update suppressions or baselines automatically. |
| Deep | On explicit request, include full compilation, tests, ABI and packaging checks, cross-platform fixtures and reliable static analysis. Report unavailable checks independently. |
| Runtime PR | Keep the existing [mandatory performance process](agents/performance.md). Do not accept the EULA automatically, start a live server as a routine lint step or substitute simulation timing for live measurements. |

Expand read-only verification for shared build logic, scanner configuration, public contracts, dependency changes and affected downstream modules. Keep cleanup within the PR diff. Separate new regressions, existing debt, blockers and checks that could not run. Fail on introduced violations, broken checks or missing required evidence. Never convert a failed import into a passing scan.

### Acceptance cases

| Situation | Expected behaviour |
| --- | --- |
| A developer makes three commits before opening a PR | No automatic Doctor runs at commit time. The pre-PR pass includes the net changes across all three commits. |
| A file changed in the first commit and was restored in the last | Leave it untouched. It has no net PR change. |
| The PR targets a release branch | Use that branch's merge base. Never assume `main`. |
| A shared API changes | Verify affected consumers, including unmodified modules. Only changed PR files may be reformatted. |
| Only a file deletion affects a module | Check the module without running a formatter on other files. |
| The target reference is unavailable | Report missing scope information. Never fall back to formatting the whole repository. |
