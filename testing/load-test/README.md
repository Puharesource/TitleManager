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

- The welcome Title and subtitle match the defaults. The Title arrives after at least 500 ms with 20, 40 and 20 ticks for fade-in, stay and fade-out.
- The welcome Actionbar is visible alongside the Title.
- The Player list shows “My Server” and “Online Players”.
- The visible Sidebar shows “My Server” and the player's own name. Another test player's name in a row fails the run.

The whole group has 30 seconds to join and verify. Failure output identifies pending players and reports their last HUD state. Each `HUD received` line counts the four displays' packets and uncompressed bytes including packet IDs, excluding frame lengths, roster traffic and non-HUD packets.

## Timing observation

The [default welcome Actionbar](../../apps/bukkit-plugin/src/main/resources/DefaultConfigs/welcome-actionbar.yml) sets a 1,000 ms first-join delay. Reproduce with the Quick command above and no fixture. Compare each `Joined` and `Verified` line against Paper's `joined the game` line in the printed log. The monotonic timer starts when the client reads Play login, before it processes HUD packets. Paper logs join times to the second, so the exact interval from the server event is unknown.

With plugin revision `f094f56`, Paper 1.21.11 build 133 and Temurin 25.0.5.1+2 on macOS ARM64, Paper logged all ten joins at 13:57:54 UTC. The clients read Play login at 13:57:54.713–13:57:54.799 UTC. Titles arrived 1,004–1,067 ms later, but Actionbars arrived after only 76–164 ms. For example, `TM0001` received its Title after 1,030 ms and Actionbar after 76 ms. Quick reports the actual delays and checks timely delivery and overlap. It does not establish that the Actionbar honors the configured initial delay.

The [welcome Scenario](../hud-simulation/src/test/kotlin/DisplaySessionTest.kt) reproduces the early delivery with the shipped defaults. The plugin now waits before starting the animation. At 50 ms per simulated tick, the test expects no Actionbar through tick 19 and exactly one at tick 20 alongside the Title.

## Cleanup and acceptance tests

Inspect the printed `run-*.log` for the full server console. The driver requests a normal server stop, stops that run's AppHost and removes its world, configuration and EULA file. Use Ctrl+C to cancel. A forced kill can bypass shutdown. If necessary, stop only that run with `aspire stop --apphost <printed-run-directory>/AppHost.java`.

To test repeated runs, safe mode, a leaked Sidebar name, a missing Actionbar and cancellation while clients are connected after accepting the EULA, run the opt-in lifecycle suite.

```sh
python3 -m unittest discover -s testing/load-test -v
```

No ordinary build, benchmark or simulation task invokes Aspire.
