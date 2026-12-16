# Isolated Paper startup check

Use this check to verify a revision's packaged plugin on a fresh Paper server. It starts no clients and provides no timing evidence for the standard profile.

Use macOS or Linux with Python 3.11+, a POSIX shell and [Aspire CLI 17.0.2](https://aspire.dev/get-started/install-cli/). Gradle selects a Java 25 toolchain for both the AppHost and Paper. Match the JDK vendor and patch version across comparisons using the bootstrap line in each Paper console log. The first run needs network access to restore Aspire and download the server. No Docker or global experimental setting is required.

Read the [Minecraft EULA](https://aka.ms/MinecraftEULA). Only if you accept, run from the root of the checkout you want to test.

```sh
./gradlew loadTest -PacceptMinecraftEula=true
```

This builds the checkout's shadow JAR, including local edits. To compare revisions, run separately in each worktree. Include the SQLite packaging fix from [#552](https://github.com/Puharesource/TitleManager/issues/552) in both baselines and candidates. Earlier builds relocate native JDBC classes and fail during enablement. Run `./gradlew :apps:bukkit-plugin:checkPackagedSqlite` to verify the packaged driver independently.

Each run uses its own temporary directory under `apps/load-test/build/`, an isolated Java AppHost and a loopback-only Minecraft port. Offline login is for local clients only. Run on a trusted machine. The private server console uses a named pipe. RCON stays off. The pinned Paper 1.21.11 build 133 and the Mojang JAR identified by its download manifest are cached per checkout and verified with SHA-256. [Server settings](server.properties) select a fresh flat world with seed 548. [AppHost.java](AppHost.java) selects UTC, G1 and a 1–2 GiB heap.

TitleManager generates shipped defaults on each startup. Optionally add `-PloadTestConfig=path/to/fixture` to copy a prepared TitleManager data directory into the temporary server before startup. Use dedicated fixtures and keep live player data out of them.

The check waits for Paper to finish loading and confirms that `tm diagnostics` reports normal mode. Paper startup failure, safe mode, timeout or missing diagnostics fail the task. Inspect the printed `run-*.log` for the full server console. The driver requests a normal server stop, stops that run's AppHost and removes its world, configuration and EULA file. Use Ctrl+C to cancel. A forced kill can bypass shutdown. If necessary, stop only that run with `aspire stop --apphost <printed-run-directory>/AppHost.java`.

To exercise the real startup, repeated runs, safe mode and cancellation after accepting the EULA, run the opt-in lifecycle suite.

```sh
ACCEPT_MINECRAFT_EULA=true python3 -m unittest discover -s apps/load-test -v
```

No ordinary build, benchmark or simulation task invokes Aspire.
