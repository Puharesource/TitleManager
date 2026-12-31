# Player storage on the JVM

The storage adapter and its worker require [experimental opt-in](../../docs/contracts.md#choose-an-extension-point).

For a Title alone, omit storage entirely. The [Arena example](../../scripts/contracts/embedded/README.md) runs without database files or a driver. To persist player choices with your own backend, add the BOM-aligned `dev.tarkan.titlemanager:minecraft-storage` library. Its [external Java consumer](../../scripts/contracts/consumer/storage/src/main/java/Storage.java) uses just the Kotlin standard library and annotations at runtime.

Implement `PlayerStore<P, H>` with your immutable preference type `P` and your Welcome history snapshot `H`. Read both in one `load` by stable player identity. Supply defaults and an empty map for a new player. Save the whole preference snapshot per player and a separate history per player and Welcome context. Construct the persistence worker once per runtime.

```kotlin
PlayerPersistence.borrowed(store) { failure -> logger.warning(failure.message) }.use { players ->
    val prior = players.load("alice").get() // Background login thread
    players.savePreferences("alice", prior.preferences.copy(sidebar = false))
}
```

See the [plugin adapter](../../apps/bukkit-plugin/src/main/kotlin/dev/tarkan/titlemanager/bukkit/storage/SqlitePlayerStore.kt) for a store using the plugin's `PlayerInfo` and `SelectionHistory`. The plugin bundles SQLite under `org.sqlite` for offline JNI linkage.

## Installed player data

Leave `playerinfo.sqlite` in the plugin directory during an upgrade. At startup TitleManager snapshots it to `data/backups/playerinfo.sqlite`, including committed SQLite WAL pages. It copies preferences and Welcome history to `data/titlemanager.sqlite` and verifies the imported keys before committing the rows and import marker together. An interrupted attempt retries on startup. A changed input gets a numbered backup on retry. Once committed, this source is ignored on subsequent starts.

The 2.3.6 `scoreboard_toggled` flag supplies Sidebar visibility unless the newer Sidebar preference already exists. The new table has no required legacy columns. Players without saved data use defaults in memory until the first preference change. A confirmed Welcome delivery saves its own history even if the player keeps every default. See [#571](https://github.com/Puharesource/TitleManager/issues/571).

Run these upgrade, reconnect and first-display checks from the repository root.

```sh
./gradlew --offline :apps:bukkit-plugin:test --tests '*LifecycleTest.*SQLite*' --tests '*LifecycleTest.a hundred*' --tests '*LifecycleTest.blocked Welcome*' --tests '*PlayerPersistenceTest'
./gradlew --offline :testing:hud-simulation:test --tests '*InstalledBossBarTest' --tests '*WelcomeScenarioTest'
```

## Lifetime and ordering

- Use `borrowed(store, onFailure)` for a store the host will close separately. Use `owned(factory, onFailure)` to open and close a store on its worker. Release partial resources if your factory throws. Close the persistence worker in either case on failed startup, replacement and shutdown. Opening an owned store and draining it at close are synchronous lifecycle barriers.
- Close from a host thread. Concurrent callers wait for the same drain. An interrupted caller retains its interrupt status after accepted writes and cleanup finish. The worker rejects attempts to close itself with `IllegalStateException`, including from a synchronous load continuation or failure callback.
- Await the load future off the server thread. Dispatch player work to its execution owner and check the same connection still owns the display. Keep active player state in the host and release it on disconnect. The worker keeps no cache of completed loads.
- Queue immutable updates after a preference change or confirmed Welcome delivery. Reads follow earlier changes. The worker can replace an outstanding write to the same player and context before a read. Each worker admits up to 4,096 waiting operations. A distinct request beyond this limit throws `RejectedExecutionException` immediately. An accepted write can still fail at the backend. The failure callback runs on the worker, so avoid waiting on that same worker or accessing a server player in the callback.
- The standalone host keeps the active preferences in memory. All SQL, including migration and connection close, runs on the worker. Config validation precedes replacement. The old worker drains before reopening the database so an immediate reconnect or reload sees saved preferences and history.

Run `./gradlew --offline :apps:bukkit-plugin:checkPackagedSqlite` with dependencies cached. The smoke process has only the shaded plugin on its classpath. Run `python3 scripts/contracts/check.py` for the external Java and embedded Bukkit examples.

## Compare a 100-player burst

With clean target and candidate worktrees, compile the [same workload](../../scripts/contracts/storage/StorageBench.kt) in each with JDK 25. Use the probe in each checkout's `scripts/contracts/storage` directory. Before #810 the workload obtains storage from the global container. Later revisions use the running plugin instance. From each root run

```sh
probe="$PWD/scripts/contracts/storage"
./gradlew --offline -I "$probe/benchmark.init.gradle" -PstorageProbe="$probe" :apps:bukkit-plugin:storageClasspath
java -cp "$(cat apps/bukkit-plugin/build/storage-classpath.txt)" StorageBenchKt
```

Alternate clean JVMs on a quiet machine. Each of ten rounds toggles the Sidebar for 100 players, records a Welcome per player, unloads everyone and verifies both choices after reconnect. Discard the first three warmups. Each `STORAGE` line reports round index, submission wall time, caller CPU for submission, end-to-end wall time, process CPU and JVM allocation. Times are nanoseconds and allocations are bytes. Process counters include background work and compilation. File-system and SQLite flush costs can vary widely. Run the separate HUD and Paper comparisons for tick and memory evidence.

### Extraction measurements

On an Apple M5 Pro with Temurin 25.0.5.1+2, compare `97de4d9d` (A) with `1eedea71` (B) in order AB, BA, AB. Each row gives the median of 21 measured rounds from three fresh JVMs per revision.

| Per 100 players | Before | After |
| --- | ---: | ---: |
| Submission wall time | 52.891 ms | 0.098 ms |
| Submission caller CPU | 27.516 ms | 0.103 ms |
| Wall time through verified reconnect | 106.805 ms | 101.929 ms |
| Process CPU | 73.631 ms | 68.573 ms |
| JVM allocation | 878,368 B | 810,960 B |

The old caller waited for SQLite writes. The new caller submits them to the storage worker. The end-to-end difference is smaller because reconnect still requires those writes to finish. Treat these short runs as descriptive. They cannot establish a tick budget or a statistically reliable change in total CPU.

The [distribution comparison](../../docs/tooling-review.md) measured 23,870,632 → 23,880,060 bytes (+9,428, 0.04%). The packaged worker, adapter and cache added 8,203 compressed bytes under TitleManager, plus 15 resource bytes and 1,210 bytes of ZIP overhead. The only added project was `minecraft:storage`. SQLite natives stayed at 12,135,006 compressed bytes, with no change to third-party dependencies.
