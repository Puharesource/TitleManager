# Checking public contracts

Run from the root with JDK 25 on `PATH` and Python 3.9 or later.

```sh
./gradlew checkArchitecture checkKotlinAbi
python3 scripts/contracts/check.py
```

The first command runs the checks included in `./gradlew check`. The second runs the [complete CI check](../scripts/contracts/check.py), including the first command, publishing to a local repository, building the release JAR and running the [external examples](../scripts/contracts/consumer). Add `--offline` once dependencies are cached. Neither command updates tracked references.

## What CI proves

- Gradle supplies the production project dependencies from non-test configurations. The [architecture check](../scripts/contracts/architecture.py) rejects cycles, directions outside [ADR 0020](adr/0020-organize-titlemanager-by-dependency-direction.md) and published libraries depending on private projects. It reads package declarations in maintained Java and Kotlin files under each project's `src` tree, excluding test source sets. Generated sources and external Maven coordinates are outside this graph.
- Four packages already have multiple owners. Bukkit API and diagnostics overlap with the plugin, legacy NMS adapters share one package, and the simulator shares another with both Paper test builds. Only the listed owners are allowed. Shrink `LEGACY_SPLITS` as those files move.
- Kotlin compares Core's JVM and JS KLib signatures and the Bukkit API's JVM signatures. The JDK's `jdeps --api-only` checks the JVM JARs for references to TitleManager internal packages, including generic return types.
- Gradle resolves TitleManager coordinates exclusively from `build/maven-repository` in a temporary build outside this repository. A Core-only animation compiles for JVM and JS and runs on JVM. Java and Kotlin plugin examples compile with only the published Bukkit API as a compile-only dependency. They need Core transitively. They then run against the shaded plugin JAR with the consumer's Kotlin runtime and neither library JAR. This checks linkage and text behaviour without starting a Minecraft server.
- [Failing fixtures](../scripts/contracts/test_architecture.py) exercise each architecture rule. The complete check also compares the real API against a disposable reference containing a removed type and deletes Core's JVM artifact from a copy of the repository. Each failure must report the expected cause.

## Reviewing an API change

The checked-in `api/*.api` files are **pre-release snapshots**. Review public and protected declarations in published modules as candidate contracts. Keep implementation details Kotlin `internal` or private. Reserve `internal` package segments for JVM-visible helpers outside the contract. The ABI filter also reserves `dev.tarkan.titlemanager.ExperimentalTitleManagerApi` for explicitly experimental declarations. Introduce that binary-retained Kotlin opt-in marker with the first experimental API. Document its use for Java consumers. Do not hide supported signatures behind a filter.

1. Run `./gradlew checkKotlinAbi`. Review the reported diff and the candidate dumps under the affected module's `build/kotlin/abi`. Check what changes for Java callers, Kotlin callers and implementers.
2. For an intentional change only, update the affected module explicitly, for example `./gradlew :modules:core:updateKotlinAbi`. Inspect the tracked diff and any new files under its `api/` directory. Include the references, changed examples and rationale with the API change. Never run an update task in CI or cleanup.
3. Rerun the complete CI check. A successful comparison alone cannot establish source compatibility, generic type safety or behaviour.

The first **stable 3.0.0** release establishes the compatibility baseline under [ADR 0016](adr/0016-define-stable-consumer-and-extension-contracts.md). At that release retain immutable signatures, consumer and provider binaries, and their original source. Throughout 3.x, compare against those released contracts, run those binaries against the candidate and recompile the original sources. Today's examples exercise the current candidate only.

## Adding a module

1. Use a matching Gradle path and directory under `engine`, `minecraft`, `platforms/<platform>`, `apps` or `testing`. Give each production package one owner. Register the project in `settings.gradle.kts`. Private projects participate in architecture checks automatically. Leave them out of publishing.
2. For an independently useful Kotlin library, follow [ADR 0021](adr/0021-publish-coordinated-titlemanager-libraries.md). Apply the Kotlin JVM or Multiplatform plugin followed by `maven-publish`. Configure a JVM target and the `titleManagerLocal` file repository under `build/titlemanager-local-maven` as in [Core](../modules/core/build.gradle.kts). Add its project path to `publicModules` in the [root build](../build.gradle.kts). This enables publication collection, ABI comparison and JVM signature inspection. Review and add its initial dumps as above.
3. Declare dependencies exposed in signatures with `api`. For example, current Core exposes `Flow` through `Animation.flow`, so consumers need coroutines at compile time. Keep basic portable colour, text and deterministic evaluation libraries free of that dependency when extracting them.
4. Add a consumer that depends only on the new coordinate in `scripts/contracts/consumer`. Register its compile and execution tasks in `scripts/contracts/check.py`. Exercise each supported target and check that optional dependencies stay out. When renaming modules or artifacts, update the legacy area mapping and the affected failing fixtures in the same change.
