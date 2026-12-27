# Measure standalone plugin startup and reload

Use the same JDK 25, cached dependencies and clean target and candidate worktrees on a quiet machine. Set `probe` to the absolute path of the candidate's `scripts/contracts` directory. From each root compile the same probe with the [storage benchmark's classpath task](../storage/benchmark.init.gradle).

```sh
./gradlew --offline -I "$probe/storage/benchmark.init.gradle" -PstorageProbe="$probe/runtime" :apps:bukkit-plugin:storageClasspath
java -Xms256m -Xmx1g -XX:+UseG1GC -cp "$(cat apps/bukkit-plugin/build/storage-classpath.txt)" RuntimeBenchKt
```

Alternate fresh JVMs for both revisions. Each run times one first enable of the plugin with shipped defaults, including generating files and opening SQLite. MockBukkit and the plugin instance already exist when timing starts. With no players online, the probe warms up five reloads and measures another 30. It verifies the same API remains installed across reloads.

- `RUNTIME` reports phase, elapsed nanoseconds and JVM allocation in bytes.
- `RESOURCES` reports phase, heap bytes after a collection request, registered listeners, pending tasks, registered services and live TitleManager threads. Counts must stay stable after warmup and fall to zero on disable.

The heap and allocation totals include server mocks and background work. Class loading, compilation and filesystem caches can affect short runs. Use [the HUD and Paper comparisons](../../../docs/agents/performance.md) to measure active players and tick costs.
