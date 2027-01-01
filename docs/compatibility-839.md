# TitleManager 3.0.0 compatibility rehearsal

> Historical Java 25 baseline. See [the follow-up verification](compatibility-885.md) for the current plugin and supported server JVMs.

**Release blocked on [#885](https://github.com/Puharesource/TitleManager/issues/885).** [Phase 4](https://github.com/Puharesource/TitleManager/issues/839) verified the API and integration contracts. The live results do not support advertising Minecraft 1.8 through 26.3 on Java 25 across Bukkit, Spigot and Paper. Keep the Java 25 requirement and limit the initial claim to verified Paper builds unless older hosts are repaired and retested.

Tested [a82f8a9a](https://github.com/Puharesource/TitleManager/commit/a82f8a9acdc967bb5269b8d74dc292ebdab4c925), Temurin 25.0.5.1+2 on macOS 27.2.1 ARM64. The release JAR matched [the installation rehearsal](install-upgrade-838.md) at SHA-256 `f4ba52b1440f0d099f7f1fde40cbc9c63325431cee2071a90d9689e0947fc6c6`. The [machine-readable matrix](compatibility-839.json) records every server build, SHA-256, selector result, observed outcome and applicable client decoder.

## Live servers

All 35 sampled releases selected Full in the generated table. Only 11 delivered the default design without class conversion errors. Each server used a disposable directory and the same plugin JAR, with no third-party providers. Startup failures occurred before client delivery could be tested.

| Server builds | Count | Observed on Java 25 |
| --- | ---: | --- |
| Spigot 1.8, 1.8.3, 1.8.8, 1.9, 1.9.4, 1.10.2 | 6 | Enable failed in [BukkitBatch](../apps/bukkit-plugin/src/main/kotlin/dev/tarkan/titlemanager/bukkit/concurrency/CoroutineScopeManager.kt). The scheduler lacks `getMainThreadExecutor(Plugin)`. All 16 sampled Spigot scheduler interfaces lack this method. |
| Spigot 1.11.2, 1.12.2 | 2 | The server's SQLite driver loaded first and lacked a Mac/aarch64 native library. Other architectures remain unverified. |
| Spigot 1.13, 1.13.2, 1.14.4, 1.15.2, 1.16.1, 1.16.3, 1.16.5, 1.17.1 | 8 | The launchers rejected Java 25 before plugin loading. Their stated maximums ranged from Java 11 to 16. |
| Paper 1.20.2 build 318 and 1.20.4 build 499 | 2 | Normal diagnostics and all four displays, but the server converter logged 728 and 731 errors respectively. ASM rejected Java class file version 69. |
| Paper 1.20.5 build 22, 1.20.6 build 151, 1.21 build 130, 1.21.1 build 133, 1.21.3 build 83 and 1.21.4 build 232 | 6 | Plugin remapping failed on class file version 69. The server could reach Done without loading TitleManager. On 1.21 a separate native spark crash followed. Disabling spark reproduced the remapping failure without the crash. |
| Paper 1.21.5 build 114, 1.21.6 build 48, 1.21.7 build 32, 1.21.8 build 60, 1.21.9 build 59, 1.21.10 build 130 and 1.21.11 build 133 | 7 | Normal diagnostics and all four displays without conversion errors. |
| Paper 26.1.1 build 29, 26.1.2 build 74, 26.2 build 135 and 26.3 build 278 | 4 | Same delivery result. The 26.3 server also logged a movement warning for the headless client during login. |

Paper classified the tested 1.20.5, 1.21.5, 1.21.9 and 26.1.1 builds as Alpha. No build was available from the Paper builds endpoint for 1.21.2 or 26.1. No unsampled fork, release, OS or JVM is implied by these results.

### How delivery was checked

Start from an empty plugin directory with bStats disabled. Bind an offline test server only to loopback, disable compression and use a disposable flat world. Run `java -Xms512m -Xmx1500m -XX:ActiveProcessorCount=4 -jar server.jar nogui` after accepting the Minecraft EULA. Check startup errors as well as `tm diagnostics`. The [Spigot inputs](../testing/hud-simulation/servers.gradle.kts) came from Gradle's resolved server fixtures. Paper inputs came from the corresponding builds in the Paper downloads service and matched their published hashes.

For each successful enable, a temporary headless client used the [matching protocol number](../testing/hud-simulation/src/main/kotlin/Releases.kt), joined as HudProbe and recorded Play packets for at least seven seconds. The [HUD client](../testing/hud-client/src/commonMain/kotlin/dev/tarkan/titlemanager/hud/Client.kt) decoded the animated Skyhaven Player list, Status Sidebar with name, online count and time, Skyhaven Title with 8/32/10 phases and personalised subtitle, and the delayed Tab Actionbar. The 1.20.2 Sidebar placed values beside labels. On 1.20.4 they were right-aligned. For shared decoder versions the HUD IDs were checked against the server's own protocol registrations. This checks packets and reconstructed state. Game rendering, resource packs and graphical clients were outside this run.

The [reusable Arena probe](../testing/load-test/embedded.py) on Paper 1.21.11 build 133 delivered and cleared the Title in six packets and 76 bytes both alone and alongside the installed plugin. Both runs left Arena's data directory absent.

## Selection, fallback and integration checks

- The [generated table](../skills/titlemanager-minecraft-config/references/configuration.md#minecraft-compatibility) regenerated without a diff. The [matrix](../testing/hud-simulation/MATRIX.md) selected 61 Full and 14 Partial paths across 75 releases. All 14 partial paths lack the Player list. Twelve also lack Actionbar and custom Title timings. The 1.14.1 and 1.16 fallbacks retain both. The 1.7.10 negative control is unsupported. Partial fallback coverage is simulated.
- The [independent references](../testing/hud-simulation/REFERENCES.md) and route checks cover 32 automatic and 34 forced routes, all 15 direct factories, legacy field limits, RGB fallback, JSON and NBT, score display and team encoding. Paper 1.20.2 and 1.20.4 API and forced NMS streams each matched their own captures. Equivalent visible text does not imply identical bytes.
- [Diagnostics](../apps/bukkit-plugin/src/test/kotlin/TitleManagerPluginDiagnosticsTest.kt) and [safe mode](../apps/bukkit-plugin/src/test/kotlin/TitleManagerPluginSafeModeTest.kt) covered adapted defaults, explicit unsupported displays, permission-filtered recovery commands and reload. Tests verified update tracks, the shared bStats opt-out, malformed metrics settings and removal of CombatLogX from dependencies and advertised hooks.
- [Packaged provider tests](../apps/bukkit-plugin/src/test/kotlin/PackagedProvidersTest.kt) covered missing interfaces, failed and unresolved calls, recovery, economy, permissions without groups, groups alone and partial Vault service availability. [Scenarios](../testing/hud-simulation/src/test/kotlin/IntegrationScenarioTest.kt) checked canonical and legacy PlaceholderAPI requests, shared refreshes, literal provider output and per-recipient transformations. BungeeCord tests distinguished unavailable counts from delayed zero and verified timeout, late replies, reconnect, reload and disable. Provider-present tests used controlled services and proxy replies. Live Paper runs verified the absent or disabled paths. No production proxy or third-party installation was used.

## Consumer and provider compatibility

[ADR 0016](adr/0016-define-stable-consumer-and-extension-contracts.md) protects the presentation engine, shared duration and HUD definitions, owner-bound Bukkit API, and animation and placeholder extension contracts from stable 3.0.0. Platform implementation, embedding, custom readers and storage, and conformance utilities remain experimental. NMS, simulation and installed configuration internals remain outside the contract. Signature checks found no leaks. The negative Kotlin opt-in and internal registration probes failed as expected. Java callers must observe the opt-in marker themselves.

[Installed service tests](../apps/bukkit-plugin/src/test/kotlin/InstalledServicesTest.kt) exercised required and optional lookup, two owners, reload, stale cleanup and disable. The [migration guide](pre-release-migration.md) correctly identifies the 2.3.6 source and binary break. Consumers must migrate to `TitleManagerServices.requireFor(plugin)` or `findFor(plugin)` and recompile. No additional public API break was found in the candidate rehearsal.

The staged BOM and external dependency checks passed. A disposable snapshot held 35 signatures, seven JARs and 72 source, build and reference files. Five JVM runs replayed unchanged binaries before source recompilation. Archived strict TypeScript consumers ran against the staged browser package. The additive build passed. Deliberate ABI, provider, method, dependency, declaration and frame breaks were detected. JVM, macOS ARM64 and Chromium agreed on all 20 presentation samples. JVM and Chromium agreed on six Sidebar frames. The snapshot is a rehearsal only. Reserve the immutable fixture for the stable tag.

## Reproduce the repository checks

Use the [contract prerequisites](contracts.md), [simulation setup](../testing/hud-simulation/README.md#verify-the-simulation) and [website and publishing commands](../testing/hud-simulation/MATRIX.md#publishing-capabilities). The rerun passed 543 Bukkit, 741 simulation, 34 JVM client and 40 Node client tests with no skips. All 30 marketplace tests, 50 website tests, site checks, build and four compatibility browser tests passed.

```sh
python3 scripts/contracts/check.py --offline
./gradlew --offline :apps:bukkit-plugin:generateHudConfigurationGuide :testing:load-test:installDist preparePluginReleaseJar
./gradlew --offline :apps:bukkit-plugin:test --rerun :testing:hud-simulation:test --rerun \
  :testing:hud-client:jvmTest --rerun :testing:hud-client:jsNodeTest --rerun
scratch=$(mktemp -d)
python3 scripts/contracts/compatibility.py --offline --record "$scratch/rehearsal"
python3 scripts/contracts/compatibility.py --offline --against "$scratch/rehearsal"
python3 scripts/contracts/presentation.py
```

For the two Arena starts, follow the [live verification commands](../scripts/contracts/embedded/README.md#verify-the-packaged-plugin). The temporary multi-version client was separate from the repository suites. The recorded build inventory and outcomes are included here. This change only records evidence and does not change the plugin or repeat the [performance comparison](performance/scope-837.md).
