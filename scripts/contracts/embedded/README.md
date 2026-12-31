# Embed a Bukkit Title in Arena

[Arena](src/main/java/arena/Arena.java) is a Java 25 example plugin for a conventional Bukkit server thread. It shows “Round ready” when a player joins and clears it ten server ticks later. It also shows the message to players already online at enablement. It runs on Paper 1.21.11 without installing TitleManager.

## Build the example

From the repository root with JDK 25 on `PATH`, run

```sh
./gradlew syncPublicMavenRepository
version=$(sed -n 's/^titleManagerJvmVersion=//p' gradle.properties)
paper=$(sed -n 's/^titleManagerPaperApiVersion=//p' gradle.properties)
./gradlew -p scripts/contracts/embedded -Prepository="$PWD/build/maven-repository" \
  -PtitleManagerJvmVersion="$version" -PtitleManagerPaperApiVersion="$paper" verifyArena
```

Copy only `scripts/contracts/embedded/build/libs/Arena-all.jar` into a test server's `plugins/` directory and start the server. Join to see the message. Before redistributing a plugin include the [license](../../../LICENSE.md) and review notices for the bundled libraries.

The [separate build](build.gradle.kts) resolves only published coordinates. Choose Titles with `implementation("dev.tarkan.titlemanager:bukkit-titles:$version")`. Paper supplies Bukkit at runtime. Shadow relocates the library, Minecraft Platform, Text, Kotlin and annotations under Arena's package. Choose your own private package when adapting the build. Do not shade the installed service API or list TitleManager in [plugin.yml](src/main/resources/plugin.yml).

## Select features and own their lifetimes

Call `RoundTitles.start(this, getServer().getOnlinePlayers())` to opt into [the Title feature](src/main/java/arena/RoundTitles.java). Omit that call if the round has no Title. Arena owns the join and quit listeners, one current binding per active recipient and one delayed clear per binding. Both the Title and its timings are immutable. Replacements cancel the previous clear. After a clear or disconnect there is no recurring task or retained player. Call `close()` on disable. A failed startup closes the bindings acquired so far and unregisters the listeners. Repeated closure is safe.

The Bukkit scheduler belongs to the server. Cancel only the feature's own tasks. Storage, commands, configuration files, copied defaults, metrics, update checks and third-party integrations have no part in this assembly. Add any separate host services explicitly and manage their lifetimes separately.

Arena never looks up or publishes a Bukkit service. Its clear can erase a Title another plugin showed during those ten ticks. Neither runtime can identify the other's writes. When plugins need coordinated replacement, use the [installed service](../../../platforms/bukkit/titles/README.md#use-the-installed-service) together. Disabling configured displays on the installed plugin leaves it installed.

## Verify the packaged plugin

`verifyArena` inspects the runtime dependencies and shaded archive. [MockBukkit](src/verification/java/CheckArena.java) loads the packaged example without TitleManager, checks the clear at tick ten and counts pending tasks through 16 disconnects, replacement, failed startup, disable and repeated closure. A separate task owned by the same host plugin must still run. The [full contract check](../../../docs/contracts.md) also loads the TitleManager release JAR and [acquires a service for a separate Guide plugin](src/verification/java/CheckCoexistence.java). Guide keeps the same handle while Arena delivers a Title and clears it on disable. The optional lookup returns no service after TitleManager shuts down.

For live verification, build Arena above and follow the [EULA setup](../../../testing/load-test/README.md#one-time-setup). On macOS or Linux with Python 3.11+ run from the root

```sh
./gradlew preparePluginReleaseJar :testing:load-test:installDist
(cd testing/load-test && python3 embedded.py \
  ../../scripts/contracts/embedded/build/libs/Arena-all.jar \
  "../../build/release-assets/TitleManager-$version.jar")
```

The [live check](../../../testing/load-test/embedded.py) uses the Quick profile's pinned Paper build and isolated loopback settings. It starts Paper directly twice, first with Arena alone and then with both plugins. The [client](../../../testing/load-test/src/main/kotlin/Embedded.kt) expects six Title packets totalling 76 bytes including packet IDs. It checks both lines, timing and the explicit clear. It disconnects after the clear, before any subsequent configured Welcome. The server must leave Arena's data folder absent and the first run must also leave TitleManager's folder absent. Logs stay under `testing/load-test/build/`. This opt-in test measures delivery only. The standalone plugin's dependencies, runtime and defaults are unchanged by this example.
