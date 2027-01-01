# Reviewing dependency changes

From a clean candidate checkout with JDK 25 and Python 3.11 or newer, point the review at a clean checkout of the actual PR target.

```sh
python3 -B .github/scripts/dependency_review.py /path/to/target
```

The [review](../.github/scripts/dependency_review.py) builds both release JARs with the [distribution collector](tooling-review.md#compare-the-bukkit-distribution). Keep its Markdown output with the revisions in PR Evidence. Gradle writes build outputs and caches. The command leaves dependency declarations and verification metadata alone.

- **Download and graph.** Compare compressed bytes, ZIP overhead and added or removed Bukkit dependencies by scope. Follow the parent coordinates in **Via** for transitive changes.
- **Legacy Spigot.** Compare the resolved Gradle identifier, JAR manifest `Implementation-Version`, selected Maven repository URL and SHA-256 per legacy adapter and simulation fixture. Gradle exposes the selected repository through an internal accessor. If it disappears, the report marks the source unavailable. It never guesses from repository order.
- **Upgrades.** Check Maven metadata at the selected repositories for the candidate's direct Bukkit application dependencies, including tests. Compare numeric releases and Paper stable builds. Missing metadata, unsupported version formats and failed requests appear as unavailable. Use `--offline` for cached Gradle inputs and local Maven repositories only. A failed build stops the comparison.
- **Usage.** Inspect duplicate class paths across external JARs on the main compile classpath. Review direct dependencies with no matching Java or Kotlin package imports. This heuristic can miss fully qualified references, generated code, resource loading, services, reflection and shading. For example, check SQLite JDBC and SLF4J NOP at runtime before considering removal.
- **Verification.** Compare counts of resolved external Bukkit and legacy JARs matching explicit SHA-256 entries by coordinate and filename. Review missing entries and mismatches individually. Exemptions do not count as digest matches. This inventory excludes POMs, build plugins and non-JVM targets.

Two builds today can resolve the same mutable snapshot even if yesterday's bytes were different. Preserve the observed baseline when reviewing a known build by adding `--save /path/to/baseline.json` (omit the target to capture only). Pass that file in place of the target directory on a later run. A saved inventory is evidence of what Gradle resolved at capture time. No digest is approved. Use a fresh filename for each capture.

Replay the changed, unchanged and unavailable cases in [#842](https://github.com/Puharesource/TitleManager/issues/842) with `python3 -B .github/scripts/test_dependency_review.py` and `python3 -B .github/scripts/test_distribution.py`. The fixtures use disposable local repositories and release archives. The review runs outside the plugin and changes no shipped dependency or default, so the review tooling itself is exempt from runtime benchmarks and Paper. Apply the [performance requirements](agents/performance.md) to actual dependency changes.

## Other update checks

Review GitHub Actions, Gradle build tooling and the Bun website separately.

- Check the programmatic catalog in `settings.gradle.kts`, versions from properties and nonstandard build logic. Review vulnerabilities separately from version updates.
- Match the wrapper JAR and `distributionSha256Sum` in [wrapper properties](../gradle/wrapper/gradle-wrapper.properties) to the [published Gradle checksums](https://gradle.org/release-checksums/). Both matched 9.9.4 in the pilot. Review changes to the scripts and distribution URL too. Keep existing Gradle setup in CI.
- Review the website's text `bun.lock` with its manifest and retain `bun install --frozen-lockfile`.

## Gradle integrity pilot

**Only the org.xerial group is covered.** The root [verification metadata](../gradle/verification-metadata.xml) explicitly exempts every other group while we stage [Gradle verification](https://docs.gradle.org/current/userguide/dependency_verification.html). A new Xerial artifact or changed bytes require review. The first run may need network access for additional metadata.

Compare the SQLite JDBC JAR, sources and Javadoc digests with both the [publisher release](https://github.com/xerial/sqlite-jdbc/releases/tag/3.55.0.0) and [Maven Central](https://repo.maven.apache.org/maven2/org/xerial/sqlite-jdbc/3.55.0.0/). The POM digest came from Central alone. Review the POM and compare the actual downloads with `shasum -a 256`. Investigate differences before editing metadata. When upgrading, also update the [disposable probe](../scripts/test-dependency-verification.sh). Expand the verified groups only after checking each artifact and narrowing the exemption.

Run `scripts/test-dependency-verification.sh` and `./gradlew :apps:bukkit-plugin:checkPackagedSqlite`. The probe resolves the reviewed release and replays a changed copy from a temporary Maven repository offline. Before adding metadata Gradle accepted the changed JAR. With metadata it accepted the release and rejected the copy. The packaged JDBC smoke test also passed.

Legacy Spigot snapshots can change bytes under one version. A version lock cannot prevent this. They remain outside checksum coverage. For adapter updates record the resolved snapshot revision, source repository and digest, compare changes and rerun packet tests. Require immutable reviewed artifacts or verified publisher signatures before extending coverage to these snapshots.

## JVM dependency advice

On a disposable export of `e7e3990a`, apply `id("com.autonomousapps.dependency-analysis") version "3.21.0"` in the root plugins block and the same ID without a version in the Bukkit API and plugin builds. Gradle rejected the initial run because analysis read generated localization without a task dependency. Add this to the disposable plugin build.

```kotlin
tasks.matching { it.name == "explodeCodeSourceMain" }.configureEach {
    dependsOn("generateI18n4kFiles")
}
```

Run `./gradlew :platforms:bukkit:api:projectHealth :apps:bukkit-plugin:projectHealth`. Read each module's `build/reports/dependency-analysis/project-health-report.txt`. The [analyzer](https://github.com/autonomousapps/dependency-analysis-gradle-plugin) stays outside the regular build.

| Pilot advice | Review |
| --- | --- |
| No Bukkit API changes | JVM bytecode cannot establish core JS or native usage. Verify each consumer separately. |
| Remove Imaging, defaults, two shared NMS modules and Jupiter parameters | The [Imaging experiment](tooling-review.md#packaging-experiment) supports further review. The JAR includes 13 default YAML resources. Check resource loading, adapter linkage and test runtime resolution before removing declarations. |
| Consider runtime-only SQLite, SLF4J NOP and 15 adapters | SQLite uses reflective loading and JNI. The archive contained the JDBC service and 15 factory entries for `ServiceLoader`. Preserve binding, discovery, reobfuscation and packaged smoke tests. |
| Expose Paper and other implementation dependencies, declare transitive Adventure libraries directly | The application shades and relocates Adventure, including MiniMessage. Check the actual published API and packaged serializers before changing scopes. |

## Security scan coverage

The [CodeQL workflow](../.github/workflows/codeql.yml) runs one job per extractor. Its [report](../.github/scripts/codeql-coverage.py) compares successful extraction diagnostics in SARIF with tracked paths. It labels partial coverage, fails for absent evidence and separates Java from Kotlin. Extraction counts cannot establish finding quality.

A local CodeQL CLI 2.27.7 pilot used a clean export of `e7e3990a`, build mode `none` and the diagnostic queries tagged `successfully-extracted-files`. These counts predate the workflow itself.

| Tracked sources | Extracted | Limits |
| --- | ---: | --- |
| Actions | 3/3 | Workflow YAML |
| Python | 22/22 | Python files |
| JavaScript | 23/29 | Six files under `.agents/skills` were missed |
| TypeScript | 85/85 | 69 Astro templates outside coverage |
| Java | 18/18 | Incomplete classpath. CodeQL could not fetch all Gradle suggestions, including Kotlin/JS artifacts. |
| Kotlin | 0/475 | [No-build Java excludes Kotlin](https://docs.github.com/en/code-security/reference/code-scanning/troubleshoot-analysis-errors/kotlin-detected-in-no-build). The project's 2.5.0 compiler exceeds [CodeQL's 2.4.2x limit](https://codeql.github.com/docs/codeql-overview/supported-languages-and-frameworks/). The 37 Kotlin scripts are also outside coverage. |

For a local replay use `python3 .github/scripts/codeql-coverage.py java-kotlin /path/to/sarif-directory` from the analyzed checkout. Use the other workflow matrix names for their reports. Revisit Kotlin with a traced build once the compiler is supported. Confirm extraction for each intended source set before claiming coverage.
