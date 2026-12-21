# Player storage on the JVM

For a Title alone, omit storage entirely. The [Arena example](../../scripts/contracts/embedded/README.md) runs without database files or a driver. To persist player choices with your own backend, add the BOM-aligned `dev.tarkan.titlemanager:minecraft-storage` library. Its [external Java consumer](../../scripts/contracts/consumer/storage/src/main/java/Storage.java) uses just the Kotlin standard library and annotations at runtime.

Implement `PlayerStore<P, H>` with your immutable preference type `P` and your Welcome history snapshot `H`. Read both in one `load` by stable player identity. Supply defaults and an empty map for a new player. Save the whole preference snapshot per player and a separate history per player and Welcome context. Construct the persistence worker once per runtime.

```kotlin
PlayerPersistence.borrowed(store) { failure -> logger.warning(failure.message) }.use { players ->
    val prior = players.load("alice").get() // Background login thread
    players.savePreferences("alice", prior.preferences.copy(sidebar = false))
}
```

See the [plugin adapter](../../apps/bukkit-plugin/src/main/kotlin/dev/tarkan/titlemanager/bukkit/storage/SqlitePlayerStore.kt) for a store using the plugin's `PlayerInfo` and `SelectionHistory`. The plugin bundles SQLite under `org.sqlite` for offline JNI linkage. It still migrates the 2.3.6 `scoreboard_toggled` preference once and supports new rows with the legacy required column. See [#571](https://github.com/Puharesource/TitleManager/issues/571).

## Lifetime and ordering

- Use `borrowed(store, onFailure)` for a store the host will close separately. Use `owned(factory, onFailure)` to open and close a store on its worker. Release partial resources if your factory throws. Close the persistence worker in either case on failed startup, replacement and shutdown. Opening an owned store and draining it at close are synchronous lifecycle barriers.
- Await the load future off the server thread. Dispatch player work to its execution owner and check the same connection still owns the display. Keep active player state in the host and release it on disconnect. The worker keeps no cache of completed loads.
- Queue immutable updates after a preference change or confirmed Welcome delivery. Reads follow earlier changes. The worker can replace an outstanding write to the same player and context before a read. Each worker admits up to 4,096 waiting operations. A distinct request beyond this limit throws `RejectedExecutionException` immediately. An accepted write can still fail at the backend. The failure callback runs on the worker, so avoid waiting on that same worker or accessing a server player in the callback.
- The standalone host keeps the active preferences in memory. All SQL, including migration and connection close, runs on the worker. Config validation precedes replacement. The old worker drains before reopening the database so an immediate reconnect or reload sees saved preferences and history.

Run `./gradlew --offline :apps:bukkit-plugin:checkPackagedSqlite` with dependencies cached. The smoke process has only the shaded plugin on its classpath. Run `python3 scripts/contracts/check.py` for the external Java and embedded Bukkit examples.

## Compare a 100-player burst

With clean target and candidate worktrees, compile the [same workload](../../scripts/contracts/storage/StorageBench.kt) in each with JDK 25. Set `probe` to the absolute path of the candidate's `scripts/contracts/storage` directory. From each root run

```sh
./gradlew --offline -I "$probe/benchmark.init.gradle" -PstorageProbe="$probe" :apps:bukkit-plugin:storageClasspath
java -cp "$(cat apps/bukkit-plugin/build/storage-classpath.txt)" StorageBenchKt
```

Alternate clean JVMs on a quiet machine. Each of ten rounds toggles the Sidebar for 100 players, records a Welcome per player, unloads everyone and verifies both choices after reconnect. Discard the first three warmups. Each `STORAGE` line reports round index, submission wall time, caller CPU for submission, end-to-end wall time, process CPU and JVM allocation. Times are nanoseconds and allocations are bytes. Process counters include background work and compilation. File-system and SQLite flush costs can vary widely. Run the separate HUD and Paper comparisons for tick and memory evidence.
