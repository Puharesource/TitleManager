# Stress and Soak on Paper

Run these profiles explicitly on a trusted, idle machine. Neither is required for a routine runtime PR. Use [Standard](STANDARD.md) for that check. Follow the [Quick prerequisites, EULA and cleanup instructions](README.md) first. The commands below assume you have read and accepted the [Minecraft EULA](https://aka.ms/MinecraftEULA).

## Stress

```sh
./gradlew loadTest -PacceptMinecraftEula=true -PloadTestProfile=stress
```

This runs 500 and then 1,000 clients, starting fresh Paper and client JVMs for each tier. Omit `loadTestPlayers` and `loadTestConfig`. Check the open-file limit (`ulimit -n`) before starting. Allow at least 4,096 descriptors per process for 1,000 sockets, libraries and world data. Leave headroom for native memory, Gradle and Aspire in addition to the 5 GiB Paper and 1 GiB client heap limits.

Clients connect in groups of 20 spaced 600 ms apart. They remain connected after [the welcome checks](README.md#what-quick-verifies) to verify their own Sidebar, online count, Player list and animation progress for six seconds after two seconds of warmup. Stress uses shipped TitleManager defaults. It sets the respawn radius to 128 blocks, player tracking to 12 blocks and view distance to two chunks to limit unrelated collision, entity and terrain traffic. Paper still distributes roster updates to the whole population. Keep join and disconnect spikes separate from steady tick cost.

Read each `Performance report` JSON with its matching CSV and Paper log under `apps/load-test/build/`. See [measurement scope](MEASUREMENTS.md) for CPU attribution, post-GC retained heap, pending Bukkit tasks and JFR. Compare the same player count on clean revisions under matching conditions and repeat before drawing conclusions. A single slow run cannot establish a regression.

## Soak

```sh
./gradlew loadTest -PacceptMinecraftEula=true -PloadTestProfile=soak
```

By default one Paper JVM and one client JVM run 120 cycles. Use `-PloadTestCycles=2` for a short acceptance check or choose up to 1,000 cycles for a longer investigation. Allow disk space for world and player files, logs, CSV and reports. The test removes the temporary worlds, configuration and EULA on exit. The [Quick cancellation steps](README.md#cleanup-and-acceptance-tests) also apply to long runs.

Each cycle connects 100 new identities. After the same welcome, warmup and steady checks as Stress, a reload replaces the displays with the animated fixture. Half the group moves to the Nether. Clients verify player, world and online placeholders before a second reload restores the default displays. Everyone leaves, then Paper runs empty for three seconds after a one-second disconnect interval.

Before closing connections, clients wait for Paper to acknowledge the numbered disconnect phase. Paper samples the phase at tick start and the population at tick end. Closing earlier can make the last reload tick appear to have lost its players. The profile still rejects any reload sample with a missing player.

Compare numbered `steady` phases with other 100-player steady phases, and `cleanup` with other zero-player cleanup phases. The report's `growth` section gives signed changes between the first and last sample for each population. Review the intermediate samples too. A stable active-minus-empty gap suggests a cost tied to live players. Repeated growth after cleanup warrants investigation. Whole-server heap can grow as Paper loads chunks and sees new identities.

Only Soak installs the [resource probes](probe/Resources.java). They track managers from each reload through weak references. After a full collection the agent counts player contexts, SQLite player cache entries and active jobs reachable from both TitleManager coroutine roots, including the roots themselves. The job tree can change while sampled. The platform thread count covers the whole JVM and excludes virtual threads. These probes cannot see detached jobs or unrelated caches. Update the probe when changing the measured classes or fields.

`retainedPlayers` lists disconnected Bukkit player objects still reachable at a cleanup collection. Check which names survive *multiple* collections. Paper or another server component may be holding a reference. A name in one sample does not identify a leak or its owner. The test only retains weak references to players.

## Generator health and incomplete runs

`clients` covers the separate load-generator JVM. A virtual thread checks how late it wakes after a 100 ms sleep. `maxLagMs` over 500 ms marks the generator as `saturated`. This is a warning that client verification may be unreliable. It can also reflect host pauses. A low value cannot exclude a bottleneck on an individual connection. For each verified phase, `hudPackets` and `hudBytes` count the client-side check interval. Paper tick phase boundaries can differ by a tick or a polling interval.

An incomplete workload fails Gradle and prints the path to a separate `.incomplete.json` report. Inspect achieved session counts, client lag, Paper logs and available ticks before attributing the failure. Neither client saturation nor an incomplete run establishes a plugin regression.

Run the opt-in acceptance suite after accepting the EULA. It runs both tiers, a short Soak and a deliberate pause and termination of the isolated Stress client JVM.

```sh
ACCEPT_MINECRAFT_EULA=true python3 -m unittest discover -s apps/load-test -p scale_acceptance.py -v
```
