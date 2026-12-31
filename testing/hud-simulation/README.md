# Verify a HUD locally

For interactive examples, open the [Playground](https://titlemanager.tarkan.dev/playground/) or customise a [Showcase design](https://titlemanager.tarkan.dev/showcase/). Keep private files on your computer. The [capture guide](SCENARIOS.md#capture-a-private-scenario) explains the local command and Scenario format.

A Replay runs the plugin again with timed inputs. Compare `packets.json`, `frame.json` and `frame.png` at the same tick. The website renders the image using bundled fonts, sample skins and textures. Check `diagnostics.json` for problems and live checks still required. Use [independent references](REFERENCES.md) to verify delivery separately.

## Check replay and downloads

[ReplaySessionTest](src/test/kotlin/ReplaySessionTest.kt) covers commands, adapter selection, reloads, simulated providers, variant seeds, player edits, disconnects and switching versions during a fade. [DesignPackageTest](src/test/kotlin/DesignPackageTest.kt) checks complete installations, focused edits over an existing baseline, missing extensions, invalid packages and the same visits across versions. These use disposable plugin directories.

The [release browser test](../../website/tests/package.spec.ts) changes a Showcase name, downloads the ZIP in Chromium and replays its actual contents on 1.20.4 and 1.8.8. The [renderer test](../../website/verify-hud-frames.ts) compares matching website and simulated frames, including a missing texture and a legacy fallback. After [website setup](../../website/README.md) run from the repository root with a fresh frame directory.

```sh
./gradlew buildDocsSite :testing:hud-simulation:test --tests ReplaySessionTest --tests DesignPackageTest --tests HudCaptureTest
(cd website && TITLEMANAGER_SITE_BUILD=1 bunx playwright test package.spec.ts)
bun website/verify-capture.ts
bun website/verify-hud-frames.ts build/hud-frames
```

## Verify the simulation

Use JDK 25 and Node.js 26. Run this once with network access from the
repository root to resolve server artifacts, Kotlin toolchains and test
dependencies and run the suite.

```sh
./gradlew :testing:hud-simulation:test :testing:hud-client:jvmTest \
  :testing:hud-client:jsNodeTest
```

[CI](../../.github/workflows/ci.yml) runs these checks alongside the plugin
and documentation build. Repeat the same matrix offline with the following
command. Each `--rerun` forces fresh tests even with unchanged inputs.

```sh
time ./gradlew --offline \
  :testing:hud-simulation:test --rerun \
  :testing:hud-client:jvmTest --rerun \
  :testing:hud-client:jsNodeTest --rerun
```

The [matrix](MATRIX.md) covers 32 matching targets, with 32 automatic and
34 forced routes. It checks all four surfaces, text limits, RGB fallback,
client state, malformed packets and [independent references](REFERENCES.md).
The [Kotlin scenario guide](SCENARIOS.md) shows how to add a test, control
virtual time and compare traces. [IntegrationScenarioTest](src/test/kotlin/IntegrationScenarioTest.kt)
changes rank, balance and lobby count at tick 9 and repeats the run.
[ReplaySessionTest](src/test/kotlin/ReplaySessionTest.kt) also changes
responses during playback and switches away and back.

Run `./gradlew preparePluginReleaseJar` to check the packaged plugin. The build rejects HUD client, simulator, MockBukkit, coroutine test and server classes there.

## Reproduce a packet mismatch

This [focused case](src/test/kotlin/ReplaySessionTest.kt) deliberately
compares two title commands. It catches the expected failure, then checks
the regenerated stream and client state. The test should pass.

```sh
./gradlew --offline :testing:hud-simulation:test --tests ReplaySessionTest.reproduceTitleMismatch --rerun
```

```text
/tm title msg Alice World<nl>One 1.8.8 (legacy-direct-nms-v1_8_R3) packet #3: expected tick 1 Alice 0x45 00072248656c6c6f22, got tick 1 Alice 0x45 000722576f726c6422
```

For a regression, match the original configuration, roster, commands and
timed inputs. Use the same adapter and recipient. With lag or custom TPS,
use the recorded tick durations to find the elapsed time. A server tick
only corresponds to 50 ms at the default speed.

## Focus on an API title

The [Hello cases](src/test/kotlin/HelloScenarioTest.kt) use the public API
with no roster packets and a static title. Run one automatic route at a time.

```sh
./gradlew --offline :testing:hud-simulation:test --tests HelloScenarioTest.hello_1_8_8 --rerun
./gradlew --offline :testing:hud-simulation:test --tests HelloScenarioTest.hello_1_20_4 --rerun
```

Each calls `api.titles.show` with `Hello`, an empty subtitle and
a duration of 2,500 ms. The plugin adds one second of stay, so Alice receives
timings (0, 70, 0), title and subtitle at tick 1. The title stays fully
visible through tick 70 and clears at tick 71. [TitleReferenceTest](src/test/kotlin/TitleReferenceTest.kt)
checks the diagnostics for missing evidence and a changed packet.

## Inspect the player list

Set `playerListOpen` to true in a capture Scenario and compare the header, roster and footer. Include timed joins and disconnects to exercise the roster. See the [Kotlin Scenario](SCENARIOS.md#include-the-player-list) and [reference captures](REFERENCES.md#player-list).
