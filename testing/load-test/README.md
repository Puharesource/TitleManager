# Quick Paper profile

Run ten automated players against a fresh Paper server to verify HUD delivery. Before opening a runtime PR, run the [100-player Standard profile](STANDARD.md) on both revisions.

For on-demand scaling and retention checks, see [Stress and Soak](SCALE.md).

Use macOS or Linux with Python 3.11+, a POSIX shell and [Aspire CLI 17.0.2](https://aspire.dev/get-started/install-cli/). Gradle selects a Java 25 toolchain for the AppHost, Paper and client JVMs. Match the JDK vendor and patch version across comparisons using the bootstrap line in each Paper console log. The first run needs network access to restore Aspire and download the server. No Docker or global experimental setting is required.

## One-time setup

Read the [Minecraft EULA](https://aka.ms/MinecraftEULA). If you accept, save that choice once in this clone.

```sh
git config --local titlemanager.acceptMinecraftEula true
```

Gradle and the Python live tests share this setting across linked worktrees. It stays out of commits. Remove it with `git config --local --unset titlemanager.acceptMinecraftEula`.

For a single invocation or CI, `ACCEPT_MINECRAFT_EULA=true` overrides the saved setting. The Gradle flag `-PacceptMinecraftEula=true` takes precedence over both. Set either override to `false` to decline for that run. Without acceptance, the Python live tests skip and the launcher stops before downloading or starting Paper.

## Run Quick

```sh
./gradlew loadTest
```

This builds the checkout's shadow JAR, including local edits. To compare revisions, run separately in each worktree. Include the SQLite packaging fix from [#552](https://github.com/Puharesource/TitleManager/issues/552) in both baselines and candidates. Earlier builds relocate native JDBC classes and fail during enablement. Run `./gradlew :apps:bukkit-plugin:checkPackagedSqlite` to verify the packaged driver independently.

Each run uses its own temporary directory under `testing/load-test/build/`, an isolated Java AppHost and a loopback-only Minecraft port. Offline login is for local clients only. Run on a trusted machine. The private server console uses a named pipe. RCON stays off. The pinned Paper 1.21.11 build 133 and the Mojang JAR identified by its download manifest are cached per checkout and verified with SHA-256. [Server settings](server.properties) select a fresh flat world with seed 548 and disable network compression for loopback traffic. [AppHost.java](AppHost.java) selects UTC, G1 and a 1–2 GiB heap for Paper.

TitleManager generates shipped defaults on each startup. Optionally add `-PloadTestConfig=path/to/fixture` to copy a prepared TitleManager data directory into the temporary server before startup. Quick still expects the shipped HUD, so use this option to reproduce failures or test settings that preserve that output. Keep live player data out of fixtures.

For per-tick TitleManager and Paper costs, separate client measurements and optional Java Flight Recorder capture, see [live measurements](MEASUREMENTS.md).

## What Quick verifies

The check waits for Paper to finish loading and confirms that `tm diagnostics` reports normal mode. Paper startup failure, safe mode, timeout or missing diagnostics fail the task.

Aspire launches a separate JVM for clients. After diagnostics, ten offline players named `TM0001` through `TM0010` join concurrently. The [loopback driver](src/main/kotlin/Connection.kt) speaks Minecraft 1.21.11 protocol 774 using the packet IDs in `minecraft-data` 3.120.0. It acknowledges teleports, chunk batches and keepalives without simulating movement or rendering terrain.

Each connection feeds real HUD packets to the [shared client](../../testing/hud-client). Check Gradle output for ten `Verified` lines and `All clients verified`. For each player, Quick checks the following within five seconds of receiving the Play login packet.

- The Skyhaven Title arrives after at least 500 ms with 8, 32 and 10 ticks for fade-in, stay and fade-out. The subtitle greets the player by name.
- The player-list tip follows the Title in the Actionbar.
- The Player list shows “Skyhaven” and an online count.
- The Status Sidebar shows the player's own name. Another test player's name in either column fails the run.

The whole group has 30 seconds to join and verify. Failure output identifies pending players and reports their last HUD state. Each `HUD received` line counts the four displays' packets and uncompressed bytes including packet IDs, excluding frame lengths, roster traffic and non-HUD packets.

## Timing observation

The [default Welcome](../../apps/bukkit-plugin/src/main/resources/DefaultConfigs/welcome.yml) schedules the Title at one second and the player-list tip at tick 72. At 20 TPS the tip follows the fade. Compare the `Joined` and `Verified` lines against Paper's join log. The monotonic timer starts at Play login. The [shipped HUD Scenario](../hud-simulation/src/test/kotlin/ShippedHudTest.kt) checks the simulated Client state on each side of the transition.

The [split Welcome Scenario](../hud-simulation/src/test/kotlin/DisplaySessionTest.kt) retains the historical check for early Actionbar delivery. At 50 ms per simulated tick the older design shows no Actionbar through tick 19 and exactly one at tick 20 alongside the Title.

## Cleanup and acceptance tests

Inspect the printed `run-*.log` for the full server console. The driver requests a normal server stop, stops that run's AppHost and removes its world, configuration and EULA file. Use Ctrl+C to cancel. A forced kill can bypass shutdown. If necessary, stop only that run with `aspire stop --apphost <printed-run-directory>/AppHost.java`.

To test repeated runs, safe mode, a leaked Sidebar name, a missing Actionbar and cancellation while clients are connected after accepting the EULA, run the opt-in lifecycle suite.

```sh
python3 -m unittest discover -s testing/load-test -v
```

No ordinary build, benchmark or simulation task invokes Aspire.
