# Checking public contracts

Run from the root with JDK 25 on `PATH`, Node.js 26 and Python 3.9 or later.

```sh
./gradlew checkArchitecture checkKotlinAbi
python3 scripts/contracts/check.py
```

The first command runs the checks included in `./gradlew check`. The second runs the [complete CI check](../scripts/contracts/check.py), including the first command, publishing to a local repository, building the release JAR and running the [external examples](../scripts/contracts/consumer). Add `--offline` once dependencies are cached. Neither command updates tracked references.

## Verify the staged libraries

Follow [Use TitleManager without a server](../engine/README.md) to choose between the aggregate, individual libraries and a BOM-aligned combination. The contract check compares every staged Maven coordinate with the BOM. It compiles and runs an external Java consumer using only Maven POMs for TitleManager, a Kotlin aggregate consumer and a strict TypeScript consumer of the release ZIP. They must reveal the same label at 473 ms with 27 ms remaining. Removing Text’s transitive JS publication must break aggregate resolution.

The engine aggregate owns no JVM classes. Its Kotlin source gives the JS linker an entry point to export all five feature libraries together. The architecture check rejects embedded classes, and each feature owns its API snapshots.

## Compare playback on macOS ARM64, JVM and Chromium

Use an Apple silicon Mac with Xcode selected, Bun and the prerequisites above. The first run downloads Kotlin/Native and its toolchain. From the repository root run

```sh
(cd website && bun install --frozen-lockfile && bunx playwright install chromium)
python3 scripts/contracts/presentation.py
```

The [check](../scripts/contracts/presentation.py) publishes the required libraries to a disposable Maven repository. An external [Kotlin program](../scripts/contracts/consumer/presentation/src/commonMain/kotlin/Replay.kt) runs on the JVM and as a native release executable. The native process starts directly without Java. Gradle checks the dependency graphs for unwanted libraries. A [TypeScript program](../scripts/contracts/presentation.ts) compiles in strict mode against the packaged declarations, then runs in Chromium. The examples supply all times directly and need no scheduler, Minecraft platform or server.

All three programs must match [five samples per effect](../scripts/contracts/presentation.txt) for typewriter, marquee, shine and gradient. Each row records the effect, start and sample time, delay until the next frame, grapheme count, fallback text and styled runs. The typewriter label starts with a combining accent across a style boundary, then a joined emoji, a key icon and punctuation. The key must retain its identity and inherited gradient colour. At 1173 ms the first Instance has skipped ahead to the icon with 27 ms left before the next change. The second started 100 ms later and shows only the accented letter. Seeking the first backwards and closing it leaves the second free to finish. At the same sample times a three-unit marquee wraps, a shine crosses the key and a rotating palette returns to its first colour after three steps.

The same command checks [Sidebar behaviour](../minecraft/sidebar/README.md) on JVM and Chromium. An in-memory server and a strict TypeScript preview must match [six frames](../scripts/contracts/sidebar.txt), including the visible score fallback on one connection and a shorter replacement layout. Only presentation engine playback is compared on macOS ARM64.

The default command fails if a target is unavailable. The Linux docs job explicitly runs `python3 scripts/contracts/presentation.py --jvm-browser` for partial evidence. Run the full comparison before freezing the API. The verification build enables `macosArm64()` with `-PverifyMacosArm64` only. Keep the production JVM and JS ABI checks and release publications separate. For a quick native test of the common fixtures use

```sh
./gradlew -PverifyMacosArm64 :engine:text:macosArm64Test :engine:animation:macosArm64Test
```

## What CI proves

- Gradle supplies the production project dependencies from non-test configurations. The [architecture check](../scripts/contracts/architecture.py) rejects cycles, directions outside [ADR 0020](adr/0020-organize-titlemanager-by-dependency-direction.md) and published libraries depending on private projects. It reads package declarations in maintained Java and Kotlin files under each project's `src` tree, excluding test source sets. Generated sources and external Maven coordinates are outside this graph.
- Each production package has one owner. The same check flags explicit imports of JVM or Minecraft server APIs in common code, including Core's remapped source directory. Compile each supported target as well. A source scan cannot establish platform independence on its own. See [the pre-release migration guide](pre-release-migration.md) for module paths, replacements and retained APIs.
- Kotlin compares JVM signatures and, for multiplatform projects, JS KLib signatures for all [public modules](../build.gradle.kts). The [JDK class-file check](../scripts/contracts/CheckSignatures.java) checks all published JVM classes together. Public and protected signatures, including generic bounds and return types, must not leak internal, experimental or unpublished TitleManager types. The aggregate must remain free of class files.
- Gradle resolves TitleManager coordinates exclusively from `build/maven-repository` in a temporary build outside this repository. A [Color-only consumer](../scripts/contracts/consumer/color) samples mixed stops and checks both JVM and JS compile and runtime graphs against the Kotlin platform dependencies and Color coordinates. A [Text-only consumer](../scripts/contracts/consumer/text) checks a custom icon and inherited styles under the same dependency restrictions. A Core-only animation compiles for JVM and JS and runs on JVM. Java and Kotlin plugin examples compile with only the published Bukkit API as a compile-only dependency. They need Core transitively. They then run against the shaded plugin JAR with the consumer's Kotlin runtime and no TitleManager library JARs. This checks linkage, gradients and text behaviour without starting a Minecraft server.
- The [standalone quest panel](../engine/animation/README.md#run-the-standalone-game) uses only the Animation coordinate. It verifies the top row after seeking, a one-step icon reveal and independent playback. The JVM and JS dependency checks also allow Text. The [Animation ES module consumer](../scripts/contracts/animation.mjs) checks the re-exported Text types, icon identity, style and next frame timing.
- The [Minecraft Expressions consumer](../scripts/contracts/consumer/expressions) compares a qualified lookup, another parser and direct construction for two recipients. It checks one lookup per evaluation and limits dependencies to Expressions, Placeholder, Text and Kotlin platform libraries.
- The [Placeholder consumer](../scripts/contracts/consumer/placeholder) resolves only Placeholder, Text and Kotlin platform dependencies. Java and Kotlin calculate with the original balance after formatting it. The [ES module consumer](../scripts/contracts/placeholder.mjs) verifies callbacks, literal input, missing values and structured aliases.
- The [Playback consumer](../scripts/contracts/consumer/playback) shares a Kotlin field with Java and checks selective updates and cancellation against the published artifact. Its [ES module counterpart](../scripts/contracts/playback.mjs) combines typed inputs and shared animations. See [the focused JVM comparison](../engine/playback/README.md#focused-jvm-comparison).
- [Packaged ES modules](../scripts/contracts/color.mjs) exercise Color, the same exports through Core, inline endpoints and a named animation in Node. The docs job repeats the colour imports in Chromium. A [Text ES module consumer](../scripts/contracts/text.mjs) checks the same visible result as the JVM example in Node. To rerun after the contract check, run `bun install --frozen-lockfile`, `bunx playwright install chromium` and `bun verify-gradients.ts` from `website/`.
- [Failing fixtures](../scripts/contracts/test_architecture.py) exercise each architecture rule. The complete check also compares the real API against a disposable reference containing a removed type and deletes Core's JVM artifact from a copy of the repository. Each failure must report the expected cause.
- [Minecraft formatting](../minecraft/formatting/README.md) runs its common fixtures on JVM and Node, checks them against Adventure on JVM, and uses the same JS tests in Chromium in the docs job. Its [external example](../scripts/contracts/consumer/formatting) checks the published library with only Text and Kotlin dependencies. Core re-exports the existing Minecraft Rich text types and lives under Minecraft. Engine projects cannot depend on Core.
- The [Titles-only server](../minecraft/platform/README.md) consumes the published Minecraft platform SPI. The external build runs it on the JVM, compiles it for JavaScript and checks both dependency graphs for server or unrelated dependencies. Run `./gradlew :minecraft:platform:allTests` for the shared JVM and Node checks.
- The [YAML consumer](../scripts/contracts/consumer/yaml) reads an in-memory design through Minecraft Authoring and checks visible values against a programmatic Sidebar. It resolves linked messages and checks extension registration and removal. [Common fixtures](../minecraft/yaml/src/commonTest/kotlin/dev/tarkan/titlemanager/minecraft/yaml/EquivalentDesignsTest.kt) compare styled frames, fallback rows and row limits on JVM and Node. The [Java BOM example](../scripts/contracts/consumer/bom) renders a YAML Sidebar from Maven POMs.
- The [custom reader](../scripts/contracts/consumer/authoring) validates and renders an in-memory design with only Minecraft Authoring. Dependency checks exclude YAML from Authoring and the engine.

The [published conformance suite](../testing/platform-conformance/README.md) runs against an external Titles-only host and an adapter with separate Title and Sidebar routes. The consumer also simulates region moves, a stall and a reconnect. It requires a conforming queue to pass and each of seven faulty queues to fail with the expected diagnostic. The [Bukkit simulation](../testing/hud-simulation/src/test/kotlin/BukkitTitlesTest.kt) runs the same timed Title check through the native adapter.

## Animation extensions

The [Animation consumer](../engine/animation/README.md#register-and-test-extensions) runs external Kotlin and Java providers, including two previews with a shared scheduler, a third-party renderer and owner removal. Node runs a separate provider against the ES module. The three-target presentation comparison registers an effect, prepares it, closes the owner and engine, then samples the caller's retained timeline.

## Embedded Bukkit plugin

The independent [Arena example](../scripts/contracts/embedded/README.md) resolves only the published Bukkit Titles library and its dependencies. The check inspects the shaded classes and exercises timed delivery and cleanup on MockBukkit. A second process checks the registered service alongside the release JAR. Use the example's separate opt-in command for live Paper verification.

The optional [JVM storage library](../minecraft/storage/README.md) has its own [standalone Java consumer](../scripts/contracts/consumer/storage/src/main/java/Storage.java). It supplies an in-memory adapter, verifies isolation and ordered writes under load, and checks that SQLite stays out of the dependency graph. Run `./gradlew --offline :apps:bukkit-plugin:checkPackagedSqlite` separately to open and reopen fresh player data through the shaded plugin.

## Calls from an installed plugin

The [Java and Kotlin consumers](../scripts/contracts/consumer/bukkit/src/main) check `findFor` and `requireFor` before enable, hold a Player list across `/tm reload`, and verify cleanup when the caller and provider disable. Run just these and the independent [Arena checks](../scripts/contracts/embedded/README.md) with cached dependencies.

```sh
./gradlew --offline syncPublicMavenRepository preparePluginReleaseJar
version=$(sed -n 's/^titleManagerJvmVersion=//p' gradle.properties)
paper=$(sed -n 's/^titleManagerPaperApiVersion=//p' gradle.properties)
core=$(sed -n 's/^titleManagerCoreVersion=//p' gradle.properties)
check_consumer() {
  ./gradlew --offline -Prepository="$PWD/build/maven-repository" \
    -PpluginJar="$PWD/build/release-assets/TitleManager-$version.jar" \
    -PtitleManagerJvmVersion="$version" -PtitleManagerCoreVersion="$core" \
    -PtitleManagerPaperApiVersion="$paper" "$@"
}
check_consumer -p scripts/contracts/consumer :bukkit:runPackaged
check_consumer -p scripts/contracts/embedded verifyArena verifyCoexistence
```

The Bukkit plugin relocates Kotlin classes inside its JAR. Consumers compile against unshaded signatures. A signature that names a relocated class can compile successfully and then throw `NoSuchMethodError` on first use.

- Use a TitleManager `fun interface` for callbacks across this boundary. For example, [GraphemeStyle](../engine/text/src/commonMain/kotlin/dev/tarkan/titlemanager/engine/text/RichText.kt) keeps the JVM descriptor independent of Kotlin's `Function2`. Kotlin and Java callers can still pass lambdas.
- A Kotlin call omitting constructor arguments can require `kotlin.jvm.internal.DefaultConstructorMarker`. Offer a top-level factory such as `richText` or explicit constructors that take all their parameters. `@JvmOverloads` helps Java callers but Kotlin may still use the marker.
- Add a [packaged consumer](../scripts/contracts/consumer/bukkit/src/main/kotlin/KotlinPlugin.kt) that exercises the intended calls through the shaded JAR. ABI snapshots of the unshaded library alone cannot detect this mismatch.

## Choose an extension point

From stable 3.0.0, [ADR 0016](adr/0016-define-stable-consumer-and-extension-contracts.md) protects these contracts across 3.x.

| Audience | Contract |
| --- | --- |
| Stable callers | Use `engine` for colours, gradients, Rich text, animations, placeholders and playback. Shared durations, Minecraft HUD Definitions, `Support` and `SupportLevel` and the owner-bound `bukkit-api` also require no opt-in. Acquire services with `TitleManagerServices.requireFor(plugin)` or `findFor(plugin)`. TitleManager implements these services. |
| Stable implementers | Register an [animation effect](../scripts/contracts/consumer/animation) or [placeholder provider](../scripts/contracts/consumer/placeholder). Existing implementations must continue to work when the engine calls them. |
| Experimental | Platform providers, capability registration, player queues, embedded Bukkit Titles, custom readers and extension decoders, custom storage and platform conformance checks can change within 3.x. |
| Internal | NMS routes, simulation infrastructure, installed plugin configuration, service registration and implementation helpers have no compatibility guarantee. |

The Minecraft libraries bring in `minecraft-annotations` transitively so isolated storage needs no engine or host. In Kotlin, put `@OptIn(dev.tarkan.titlemanager.ExperimentalTitleManagerApi::class)` on just the function that needs it, or use the [host example](../scripts/contracts/consumer/platform/src/commonMain/kotlin/TitlesDemo.kt) for a whole file. Mark your own public experimental contract with `@ExperimentalTitleManagerApi` to require downstream opt-in. In Java the marker appears in documentation and class files. The Java compiler does not enforce it. Annotate your own boundary as in [Arena](../scripts/contracts/embedded/src/main/java/arena/RoundTitles.java) and recompile and test on each upgrade.

## Reviewing an API change

The checked-in `api/*.api` files are **pre-release snapshots**. Review public and protected declarations in published modules as candidate contracts. Keep implementation details Kotlin `internal` or private. Reserve `internal` package segments for JVM-visible helpers outside the contract. The ABI filter excludes the binary-retained opt-in marker’s annotated declarations. Annotate nested classes and companions explicitly, since Kotlin emits their JVM signatures separately. Do not hide supported signatures behind a filter.

1. Run `./gradlew checkKotlinAbi`. Review the reported diff and the candidate dumps under the affected module's `build/kotlin/abi`. Check what changes for Java callers, Kotlin callers and implementers.
2. For an intentional change only, update the affected module explicitly, for example `./gradlew :minecraft:core:updateKotlinAbi`. Inspect the tracked diff and any new files under its `api/` directory. Include the references, changed examples and rationale with the API change. Never run an update task in CI or cleanup.
3. Rerun the complete CI check. A successful comparison alone cannot establish source compatibility, generic type safety or behaviour.

The first **stable 3.0.0** release establishes the compatibility baseline under [ADR 0016](adr/0016-define-stable-consumer-and-extension-contracts.md). Keep pre-release rehearsals separate from that release archive.

## Rehearse a JVM upgrade

Run `python3 scripts/contracts/check.py` from a Git checkout. Add `--offline` with warm caches. The [compatibility check](../scripts/contracts/compatibility.py) keeps seven JARs from the external builds, including two test launchers, alongside the original Java, Kotlin and TypeScript sources and expected frames. It copies tracked working files into a temporary build, adds overloads of `AnimationEngine.define` and `BukkitTitles.show`, and stages a new Maven repository, browser ZIP and plugin. It checks both overloads in the release JAR with `javap`.

The [replay build](../scripts/contracts/replay/build.gradle.kts) verifies file hashes and runs five separate JVMs before recompilation. Each resolves TitleManager only from the candidate or the explicitly embedded copy.

| Gradle task | What must work |
| --- | --- |
| `runEffects` | [Java and Kotlin effects](../scripts/contracts/consumer/animation) receive shared RichText from the new engine. Registration, default construction, playback and cleanup still work. |
| `runPlatform` | The [external platform](../scripts/contracts/consumer/conformance) implements delivery and scheduling for the candidate [conformance suite](../testing/platform-conformance/README.md) without Bukkit. |
| `runInstalled` | [Java and Kotlin consumers](../scripts/contracts/consumer/bukkit) load in a child classloader. The packaged plugin supplies the service API, including builders, overloads and callbacks across Kotlin relocation. |
| `runEmbedded` | Unshaded [Arena](../scripts/contracts/embedded) bytecode delivers and clears Titles through the candidate library with no installed TitleManager. |
| `runCoexistence` | The original shaded Arena with its own relocated libraries coexists with the new installed plugin without replacing its provider. |

After binary replay the check recompiles and runs the original JVM sources in fresh builds with Gradle's build cache disabled. It also [replays the archived TypeScript consumers](#replay-archived-typescript). It then changes the JVM name of the two-argument `show` and renames the provider method `AnimationEffect.create`. The incompatible build must still package successfully. Expect `AbstractMethodError` on the provider call and `NoSuchMethodError` for the installed and embedded consumers. A generic build failure fails CI.

On macOS ARM64 with Temurin 25, the rehearsal against the #814 layout passed all five runs and both source builds. The incompatible build failed in all three expected tasks. The console records each version, task and detected failure. The temporary builds are discarded. These probes cover selected JVM calls and MockBukkit service loading. Keep the ABI, browser, native and actual server packet checks separate.

## Replay archived TypeScript

For the [#839 rehearsal](https://github.com/Puharesource/TitleManager/issues/839), run `python3 scripts/contracts/check.py --offline` with warm caches. Save the commit from `git rev-parse HEAD` and the complete log. Look for both the initial run and the replay against `3.0.0-compat-additive`. Each unpacks its own staged ZIP into an empty project, checks all nine package identities, versions, entry points, declarations and runtime dependency lists, then compiles these consumers with strict TypeScript and NodeNext resolution.

- [Engine](../scripts/contracts/engine.mts) imports the aggregate and expects `Key 88440` with 27 ms remaining.
- [Presentation](../scripts/contracts/presentation.ts) imports Animation and Color. Its extension and four effects must reproduce all 20 archived frames in Node.
- [Sidebar](../scripts/contracts/sidebar.ts) imports Sidebar. Its two players, updates and layout replacement must reproduce six archived frames.

The rehearsal removes the Color exports from a disposable declaration file and expects TypeScript error `TS2305` for `Gradient`. It also changes the aggregate gradient result in that scratch installation. The previously compiled consumer must report `Unexpected frame`. Keep the [Chromium and native comparison](#compare-playback-on-macos-arm64-jvm-and-chromium) as a separate check of the same examples. For pre-release comparisons across commits, use the commands below with a fresh disposable directory and each checkout's snapshot version. Earlier JVM-only rehearsal archives lack the required TypeScript sources and frames. Keep them intact and record a new rehearsal fixture.

## Compare against a released JVM fixture

At stable release, use a clean checkout of the reviewed tag and a new archive directory outside the checkout. Supply the same version as the publish build. For example, once 3.0.0 is stable, run

```sh
python3 scripts/contracts/compatibility.py --version 3.0.0 --record ../fixtures-3.0.0
```

Store the directory immutably with the release commit, Maven and browser ZIPs and plugin. It contains original sources and builds, TypeScript expectations, binaries, JVM and JS API dumps and a SHA-256 manifest. Retain the manifest digest separately with the release evidence. Only replay trusted archives since they contain executable code and Gradle scripts. Recording refuses an existing directory.

From each candidate checkout, run the following against each retained release. The version defaults to the checkout's JVM version. Pass `--version` for a release build.

```sh
python3 scripts/contracts/compatibility.py --against ../fixtures-3.0.0
```

Run both commands from a Git checkout. The collector reads tracked `api/*.api` files from the worktree using the Git index. A missing tracked signature or an empty signature list stops the check. Generated Dokka package directories are excluded. See the [candidate rehearsal](candidate.md#fixture-provenance-and-recovery) for the recorded evidence.

Both commands run `checkKotlinAbi` and stage the Maven repository, browser ZIP and release JAR. A comparison verifies archive contents, runs the binaries, recompiles and executes the archived JVM and TypeScript consumers against the candidate, then prints a signature diff and exits nonzero for any differences, including additions. Review these separately against each release and retain the output. Neither command changes a reference or accepts an API difference.

## Adding a module

The BOM reads actual Maven publication names from `publicModules`, including target suffixes. The browser ZIP includes public projects providing `jsNodeProductionLibraryDistribution`. Name the generated package `@titlemanager/<project-name>` and include TypeScript declarations. For an engine feature, review whether to include it in [the aggregate](../engine/build.gradle.kts) and its [dependency check](../scripts/contracts/consumer/portable.gradle.kts).

1. Use a matching Gradle path and directory under `engine`, `minecraft`, `platforms/<platform>`, `apps` or `testing`. Give each production package one owner. Register the project in `settings.gradle.kts`. Private projects participate in architecture checks automatically. Leave them out of publishing.
2. For an independently useful Kotlin library, follow [ADR 0021](adr/0021-publish-coordinated-titlemanager-libraries.md). For a portable library, follow [Color](../engine/color/build.gradle.kts). Set the project description and `base.archivesName` to supply the Maven description and artifact ID. Apply [the shared publication script](../gradle/publish-multiplatform.gradle.kts) after configuring Kotlin Multiplatform, Maven Publish and Dokka. It attaches Dokka output and publishes the JVM, JS and root artifacts to `titleManagerLocal`. JVM-only projects can follow [Bukkit API](../platforms/bukkit/api/build.gradle.kts). Add its project path to `publicModules` in the [root build](../build.gradle.kts). This enables publication collection, ABI comparison and JVM signature inspection. Review and add its initial dumps as above.
3. Declare dependencies exposed in signatures with `api`. For example, current Core exposes `Flow` through `Animation.flow`, so consumers need coroutines at compile time. Keep portable text and deterministic evaluation libraries free of that dependency, as in [Color](../engine/color/README.md). When re-exporting JS classes from a dependency, exercise the runtime imports as well as the generated TypeScript declarations. See [Core’s linker setting](../minecraft/core/gradle.properties).
4. Add a consumer that depends only on the new coordinate in `scripts/contracts/consumer`. Register its compile and execution tasks in `scripts/contracts/check.py`. Exercise each supported target and check that optional dependencies stay out. When renaming modules or artifacts, update the publication examples, browser bundle and affected failing fixtures in the same change.
