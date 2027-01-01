# TitleManager 3.0.0 candidate verification

These results cover [#816](https://github.com/Puharesource/TitleManager/issues/816) against the twelve checks in [#758](https://github.com/Puharesource/TitleManager/issues/758). The build uses `3.0.0-SNAPSHOT`. The [stable compatibility policy](adr/0016-define-stable-consumer-and-extension-contracts.md) takes effect at the first stable release.

| Role | Git revision |
| --- | --- |
| Runtime candidate | `32e4cbe950bcb61c219c1ad4948f64eccc4bad4f` |
| PR target and original audit | `4154eea5bf1e5474a3462918cf8bed8c275d2754` |
| Paper control, derived from the target | `3528e55e3bc5a9a8ba8f5e5bd857bfc13e4dd65d` |
| Signature collection fix and fixture recording | `3779a52f65c813fba621cd3419347abc3fa15235` |
| Prior compiled consumers and CI rehearsal | `b1e1603e7d5c2d01157623b8a831f5fc098a9045` |

The rehearsal and runtime candidate have the same Git tree, `19abf5f9bd0fece6edbda81c6c3c4cc6d2ecbef0`. Use the runtime revision for performance and the tooling revision for fixture commands. The only change between them is in two Python verification files. It cannot reach the plugin, defaults or benchmarks. The packaged JAR matched byte-for-byte.

## Review follow-up

The tables and artifacts below describe the historical rehearsal at `32e4cbe9`.
Repeat verification on the final integrated commit before using results as PR evidence.

- [Installed Boss bars](../testing/hud-simulation/src/test/kotlin/InstalledBossBarTest.kt) cover a Bukkit completion listener that restarts a Countdown and binds a fresh bar. New and withdrawn subscriptions cannot receive the earlier transition. After completion the Scenario records zero HUD work through tick 80.
- [Installed Sidebars](../testing/hud-simulation/src/test/kotlin/InstalledSidebarTest.kt) keep a heading advancing through a failed row and refresh only three logo fields after a pack decline. The fallback changes on reload while the original timeline runs. Both Scenarios assert zero work after the final frame.
- [Player persistence](../apps/bukkit-plugin/src/test/kotlin/PlayerPersistenceTest.kt) blocks a store read during startup, reloads and disconnects, and checks delivery against current settings. A failed startup read disables the plugin and releases owned storage. These are connection events with a deliberately stalled external store. HUD work counts cannot measure database latency.
- [Lifecycle validation](../apps/bukkit-plugin/src/test/kotlin/TransactionalTitleManagerReloaderTest.kt) rejects missing gradients at startup and unavailable providers in reachable frames while allowing unused assets. Configuration checks run once per candidate. The [validator fixtures](../apps/bukkit-plugin/src/test/kotlin/ValidatorCliTest.kt) cover shared conversion of legacy tick durations.
- Restore the [Paper control](performance/candidate.md#standard-paper) and keep the two original pairs alongside fresh matched pairs. [Doctor](../scripts/doctor/README.md#standard-across-the-800-filename-migration) verifies the control against Git and still requires the actual target and HEAD throughout the HUD evidence.

## Evidence by acceptance check

1. **Standalone use.** The [quest panel](../engine/animation/README.md#run-the-standalone-game) ran from the published Animation coordinate. Its own Inline icon revealed in one step. The dependency checks kept Minecraft and coroutines out of the JVM and JS graphs.
2. **Formatting.** The [visual fixtures](../minecraft/formatting/README.md#verification) compared structured runs before fallback. Adventure and the existing legacy serializer supplied the JVM references. The portable tests ran on JVM, Node, Chromium and macOS ARM64, including nested styles, reset, escaping, malformed tags, literal insertion, heads, icons and grapheme boundaries. A [delivery Scenario](../testing/hud-simulation/src/test/kotlin/FormattingDeliveryTest.kt) kept the same parsed icon, delivered “Coin” on 1.20.4 and a sprite on 1.21.11, with one Title packet each through tick 40.
3. **Playback.** A native release executable, JVM program and strict TypeScript in Chromium matched [five supplied-time frames](../scripts/contracts/presentation.txt). The 1173 ms sample distinguished two start times. Seeking backwards and closing one left the other intact. The JVM and browser also matched [six Sidebar frames](../scripts/contracts/sidebar.txt).
4. **Platform.** The [external adapter](../scripts/contracts/consumer/conformance) ran from published artifacts without a server. It passed Titles-only, degraded Sidebar values, per-connection support, region transfer, stall and reconnect. Seven deliberately faulty queues each failed for the expected reason, including a stale write after reconnect. The Bukkit Title route independently ran the same contract.
5. **Embedding.** [Arena](../scripts/contracts/embedded/README.md) cleared Titles at tick ten without installing TitleManager and kept borrowed work running across repeated shutdown. The installed service survived coexistence. Plugin lifecycle and owner tests covered replacement, disable, reload and failed initialization.
6. **Extensions.** [Java and Kotlin providers](../scripts/contracts/consumer/animation) registered, played and removed effects. Two engines shared a scheduler without sharing registrations or teardown. A separate [ES module consumer](../scripts/contracts/animation.mjs) exercised the packaged JS provider API.
7. **Compatibility.** [Five JVM replays](contracts.md#rehearse-a-jvm-upgrade) ran unchanged binaries from the prior fixture against the candidate before its sources were recompiled and run. The signature comparison was clean. The additive rehearsal also passed. Removing provider and consumer methods in a disposable build caused the required `AbstractMethodError` and `NoSuchMethodError` failures.
8. **Saved designs and player data.** See the [behaviour fixtures](#behaviour-fixtures) below.
9. **Runtime costs.** See [exact Scenario work, six shuffled runs per revision and repeated Standard comparisons](performance/candidate.md).
10. **Architecture and resolution.** [Contract tests](contracts.md) checked dependency direction, unique package ownership, aggregate contents, ABI and the BOM against staged publications. Negative controls rejected a forbidden dependency, split package, removed ABI type and missing transitive Text JS and Core JVM artifacts. External Java using Maven POMs, Kotlin and strict TypeScript resolved the distributions.
11. **Distribution.** See [packaged artifacts](#packaged-artifacts) below.
12. **Contributor workflow.** The [initial cleanup rerun](cleanup/README.md) produced two empty patches. [Disposable Git tests](../scripts/doctor/test_doctor.py) exercised ordinary commits, a multi-commit draft against a release branch, rename, delete, restoration, byte-sensitive exclusions, untracked work, protected edits, missing or ambiguous bases and read-only rejection of formatting violations. Doctor checked the full target-to-candidate tree at the rehearsal revision.

## Behaviour fixtures

- [ConfigurationManagerTest](../apps/bukkit-plugin/src/test/kotlin/ConfigurationManagerTest.kt), [ValidatorCliTest](../apps/bukkit-plugin/src/test/kotlin/ValidatorCliTest.kt) and [SidebarConversionTest](../testing/hud-simulation/src/test/kotlin/SidebarConversionTest.kt) cover historical split files, a disabled legacy Sidebar, two populated names, preview, backup and migration. A conflict names both files before writing. Missing references are errors. Unavailable live inputs remain unchecked.
- [ExpressionGrammarTest](../minecraft/core/src/test/kotlin/dev/tarkan/titlemanager/parser/animation/ExpressionGrammarTest.kt) keeps the first argument colon in a legacy `${fx::wave:Hi}`. The qualified grammar resolves `fx::wave` with argument `Hi`. Provider registration cannot select syntax.
- [Equivalent programmatic and YAML designs](../minecraft/yaml/src/commonTest/kotlin/dev/tarkan/titlemanager/minecraft/yaml/EquivalentDesignsTest.kt) and the pre-release JSON reader exercised portable validation and execution. Authoring tests covered omitted values and preserved extension data. The packaged schemas and distributed Viewer were tested separately. [TournamentReloadTest](../testing/hud-simulation/src/test/kotlin/TournamentReloadTest.kt) verified failed validation leaves the accepted animation available for a late join, six Welcome reloads keep the Countdown deadline at tick 25, and disabling the old owner leaves the replacement Sidebar intact.
- [#571](https://github.com/Puharesource/TitleManager/issues/571) is closed. [Lifecycle tests](../apps/bukkit-plugin/src/test/kotlin/TitleManagerPluginLifecycleTest.kt) upgraded a 2.3.6 SQLite database. The saved player's Sidebar stayed disabled and the player without a row received the enabled default. Both accepted opposite preferences across two reopens. An interrupted copy could retry. The [packaged JDBC smoke test](../apps/bukkit-plugin/src/check/CheckPackagedSqlite.java) separately verified storage and Welcome history in a fresh JVM.

## Packaged artifacts

Run the [distribution collector](tooling-review.md#compare-the-bukkit-distribution) from the candidate on both checkouts. These release JARs have the same hashes as the corresponding Standard runs.

| Shaded JAR | Bytes | SHA-256 |
| --- | ---: | --- |
| Target | 25,240,841 | `889e8aaec21090d11e5a526511d3ba06cb9511ec466ebebdb0c9410ba99ee4f2` |
| Runtime candidate | 23,434,967 | `b29d9786f2ca3df28838056d6b0cb87e7f4c74d117d4d4b0d6af92955d2a1242` |

The download shrank by 1,805,874 bytes (7.15%). Shipped project artifacts rose from 22 to 35 as engine, Minecraft and Bukkit features became separately compiled libraries. TitleManager classes increased by 238,204 compressed bytes. Third-party artifacts fell from 32 to 28 with removal of Imaging, Commons Lang, Koin and `javax.inject`. No new third-party dependencies shipped. SQLite native files stayed at 12,135,006 compressed bytes. The external Color consumer resolved without Minecraft, persistence, scheduling or coroutine libraries.

Five service descriptors were unchanged. The sixth names the 15 repackaged adapter factories. Both SQLite licenses survived. The removed notice identified Apache Commons Imaging. `META-INF/LICENSE.txt` now carries the QOS.ch license. In separate MockBukkit JVMs with the packaged JAR, Java ServiceLoader found all 15 factories, the API registered and SQLite opened. Diagnostics changed from inactive to active for PlaceholderAPI and Vault economy with mock providers present. CombatLogX remained unsupported when present.

The runtime candidate’s `./gradlew check` passed (511 tasks). JUnit XML recorded 1,916 test cases in 268 suites, including 461 Bukkit plugin and 676 HUD simulation cases. Separate macOS ARM64 runs added 24 cases. Neither set reported failures, errors or skips. All three packaged schema tests passed. The [distributed Viewer](https://github.com/Puharesource/TitleManager/blob/32e4cbe950bcb61c219c1ad4948f64eccc4bad4f/scripts/test-hud-viewer.sh) ran replay and export checks in Chromium.

| Candidate archive | Bytes | SHA-256 |
| --- | ---: | --- |
| Maven repository | 37,499,799 | `9c1ef60f65aaa38c106115d7dda1617b036b3d5b2f2f02867875d9a857aae7b1` |
| Browser | 703,095 | `e975264efd90efcf593c307e363724b3c132cbc6d7a7ab9d35586b9d07f5ede6` |
| YAML schemas | 44,257 | `ee404a8df9bf3440544445b51a207fa5739477a123ce72f55a479e901060be6a` |
| Viewer | 65,788,150 | `4c5e8f9b37dd47a2aa73e2d84ad7c6345532f3fc74cd2ea40536dcdcc47ee9b0` |

We unpacked the Maven ZIP into an empty directory outside the checkout. Its 52 coordinates comprised the BOM and 51 matching managed coordinates. Using the external build in [the contract check](../scripts/contracts/check.py), we pointed `-Prepository` at that directory and reran the portable consumers, POM-only Java resolution and installed Bukkit calls offline. The browser check loaded nine packages from its ZIP and compiled the strict TypeScript example. Snapshot timestamps can change archive hashes on rebuild.

## Reproduce the checks

Use a clean checkout, JDK 25, Node 26, Python 3.11 or newer, [Doctor tools](../scripts/doctor/native.md), the [pinned detekt CLI](detekt.md) and Apple silicon with Xcode selected. Keep reports and fixtures outside the checkout. The [runtime report](performance/candidate.md) describes the additional live prerequisites and separate matched control. The [historical CI workflow](https://github.com/Puharesource/TitleManager/blob/32e4cbe950bcb61c219c1ad4948f64eccc4bad4f/.github/workflows/ci.yml) supplies the commands for that revision. See [current Replay checks](../testing/hud-simulation/README.md) for later builds.

```sh
(cd website && bun install --frozen-lockfile && bunx playwright install chromium)
python3 scripts/doctor/main.py check --target 4154eea5bf1e5474a3462918cf8bed8c275d2754
python3 scripts/doctor/test_scope.py
python3 scripts/doctor/test_native.py
python3 scripts/doctor/test_doctor.py
python3 scripts/test_detekt.py
scripts/test-dependency-verification.sh
python3 .github/scripts/test_codeql_coverage.py
python3 .github/scripts/test_compare_hud.py
python3 -B .github/scripts/test_distribution.py
./gradlew check
python3 scripts/contracts/check.py
./gradlew bundlePublicMavenRepository bundleBrowserPackages preparePluginReleaseJar \
  :testing:hud-simulation:bundleHudViewer :apps:bukkit-plugin:bundleConfigurationSchemas \
  :apps:bukkit-plugin:checkPackagedSqlite
node website/scripts/schema-package.test.mjs build/distributions/titlemanager-schemas-*.zip
scripts/test-hud-viewer.sh build/distributions/titlemanager-viewer-*.zip
(cd website && bun verify-gradients.ts)
python3 scripts/contracts/presentation.py
./gradlew -PverifyMacosArm64 :minecraft:formatting:macosArm64Test
```

Doctor and the full external contract rehearsal ran on the identical tree at `b1e1603e`. The latter included the additive and incompatible scratch builds, isolated Maven consumers and missing-artifact controls. Run the [live embedded example](../scripts/contracts/embedded/README.md#verify-the-packaged-plugin) separately.

The scanner tests distinguished a missing analyzer from a clean run and detected a defective Kotlin fixture before repair. The full diff reported 642 Kotlin sources, 47 existing findings, zero new and zero unclassified. Detekt light mode cannot establish type resolution. In a disposable candidate export, adding `import dev.tarkan.titlemanager.text.MissingCandidateType` to the HUD client's common `Client.kt` failed `:testing:hud-client:compileKotlinJvm` on that unresolved reference. After restoring the source, this command passed and Core's Kotlin project structure metadata was nonempty.

```sh
./gradlew --offline paperweightUserdevSetup prepareKotlinIdeaImport \
  :testing:hud-paper-json:compileKotlin \
  :testing:hud-client:compileKotlinJvm :testing:hud-client:compileKotlinJs
```

The dependency check rejected altered SQLite JDBC bytes. The [CodeQL tests](dependency-review.md) verify extraction reporting only. Legacy snapshots still have verification gaps. [Qodana was retired](tooling-review.md#qodana) after incomplete imports.

### Fixture provenance and recovery

The first `--against` on the runtime candidate passed the five binaries and both source builds, then exited 1 before comparing signatures. A broad file search selected the generated directory `platforms/bukkit/api/build/dokka/html/api/dev.tarkan.titlemanager.bukkit.api`. The [collector](../scripts/contracts/compatibility.py) at `3779a52f` reads the Git index. [Regression tests](../scripts/contracts/test_architecture.py) check generated files and directories, a missing tracked signature and an empty index. With Dokka output still present, replay against the original archive passed, including the signature comparison. The complete `python3 scripts/contracts/check.py --offline` rerun passed with warm caches, including the deliberate ABI, artifact and implementation failures.

The live [Arena example](../scripts/contracts/embedded/README.md#verify-the-packaged-plugin) delivered and cleared its Title in six packets and 76 bytes on Paper both alone and with TitleManager installed. Neither run created an Arena data directory. TitleManager data was absent in the embedded-only run. We then recorded and replayed the proposed snapshot. Both archives contain 35 signatures, seven JARs and 67 source and build files. Only the two locally packaged Java launchers changed digest between recordings.

| Manifest | SHA-256 |
| --- | --- |
| Prior rehearsal | `5d113249b6386da95ac21ecff87a2e4dcca9faa05c0cfa45a4a48c3605a15273` |
| Proposed snapshot | `0df2ba4c1f2e71b94677a5bfa5de7e503241a80992070513df2bd5a2258f62a2` |

Keep the exact trusted fixture outside Git. Verify `manifest.json` against its recorded digest before replay. The command verifies each file before loading the binaries. To recover the proposed **inputs** without that archive, check out `3779a52f` with its Git index in a clean worktree, choose an unused directory outside it and run the following.

```sh
python3 scripts/contracts/compatibility.py --record ../proposed-3.0.0-SNAPSHOT
python3 scripts/contracts/compatibility.py --against ../proposed-3.0.0-SNAPSHOT
git ls-files '*/api/*.api' | LC_ALL=C sort | while read -r file; do
    shasum -a 256 "$file"
done | shasum -a 256
```

The sorted signature inventory hashes to `9edd9ce0c0239b43062eb31a485b1c16bc72be0b2a65208e025b91b343a4c1a4`. Rebuilding timestamped JARs may give a different manifest. Preserve the original archive to prove compatibility with those exact binaries.

## Proposed 3.x compatibility baseline

Use this candidate as the reference for review. The [public modules](../build.gradle.kts) and their 35 checked-in `api/*.api` files cover JVM declarations and JS library signatures. The [coordinated publications](contracts.md#verify-the-staged-libraries), ES modules with TypeScript declarations, [installed facade](../platforms/bukkit/titles/README.md) and [external extension and platform fixtures](contracts.md#rehearse-a-jvm-upgrade) define the consumer and provider surfaces. Protect the shared types they expose. Source compatibility and applicable binary compatibility must hold in both directions. Providers must remain loadable without implementing new required methods.

Preserve the behaviour verified above, including legacy syntax, file precedence, migration backups, Sidebar ordering and score visibility, tick versus elapsed time, session replacement, resource ownership and display fallbacks. An incompatible interpretation needs explicit version selection or migration. Keep the behaviour fixtures with the source revision alongside the JVM archive.

### Limits

- Internal packages and implementation classes outside the published contracts remain private. The ABI filter reserves `dev.tarkan.titlemanager.ExperimentalTitleManagerApi` for explicitly opted-in experiments. This revision declares no API with that marker. Do not silently drop a public type from later snapshots.
- Production targets are JVM and JS where published. macOS ARM64 verifies presentation and formatting, with no native ABI promise. The live test covers one Paper build. Simulated references do not certify every live release, translated protocol, third-party integration or proxy. Mixed-version packets [#529](https://github.com/Puharesource/TitleManager/issues/529), network coordination [#630](https://github.com/Puharesource/TitleManager/issues/630) and shared editor support [#726](https://github.com/Puharesource/TitleManager/issues/726) remain separate.
- The [performance comparison](performance/candidate.md#interpretation) records an unresolved login burst and inconclusive live measurements. The documentation site's npm installation reported six high-severity advisories, also present in the rehearsal. This evidence does not establish a clean security scan.

At the first stable release, [record a fresh immutable fixture](contracts.md#compare-against-a-released-jvm-fixture) from the reviewed tag with its exact release version. Keep its manifest digest, source revision, plugin, Maven and browser archives, release schemas and behaviour fixtures. Replay each retained fixture before recompiling its original sources for later 3.x candidates. Review every signature difference. This check creates no release, tag or public package.
