# Fresh installs and 2.3.6 upgrades

[Phase 3 of the 3.0.0 release checks](https://github.com/Puharesource/TitleManager/issues/838) passed on [2f448cb7](https://github.com/Puharesource/TitleManager/commit/2f448cb73c747c1f88da0df152bf690c60d6dd6d). The packaged `TitleManager-3.0.0-SNAPSHOT.jar` had SHA-256 `f4ba52b1440f0d099f7f1fde40cbc9c63325431cee2071a90d9689e0947fc6c6`. The rehearsal used Temurin 25.0.5.1+2 and Paper 1.21.11 build 133 on macOS ARM64.

The first run on `104016ca` exposed [#884](https://github.com/Puharesource/TitleManager/issues/884). Applying text conversion to a split Welcome could replace the file without a backup. The [fix](https://github.com/Puharesource/TitleManager/commit/2d81088af5d914964f957976333d30f169d8436d) uses the existing numbered backup routine for every file replaced by the offline converter. It adds one copy per changed file on explicit apply. Server startup, HUD rendering and the save queue are unchanged. The checks below were repeated with the fixed JAR.

## Packaged plugin on Paper

Six starts used disposable copies, loopback connections and the [protocol client](../testing/load-test/src/main/kotlin/Connection.kt) with the [HUD decoder](../testing/hud-client/). The comparison used the released [2.3.6 resources](https://github.com/Puharesource/TitleManager/tree/d49bb1e3c88dd244f40c2c6fedea1e12188d644c/src/main/resources) and synthetic player data. The old plugin itself was not run. Only the update check was switched off in the stock live copy. The unmodified original also passed offline validation.

| Input | Observed result |
| --- | --- |
| Empty TitleManager directory | Generated 12 YAML files, both animation files and SQLite. Validation returned no errors or warnings. The client received an animated Skyhaven Player list, Status rows, a personalised Welcome with 8/32/10 tick phases and the later Tab hint. |
| Invalid `sidebar.yml` containing `rows: [` | `tm reload` identified the file and position. The animated Status heading continued on the same connection. Changing the original heading to Recovered and reloading replaced it successfully. |
| Released configuration and both animation files | The backup matched the input byte for byte. All ten rows retained their order and visible scores from 9 to 0. The formatted header, clocks, online count and moving dividers arrived on the client. The design kept 50 ms refreshes, a 20 tick Welcome delay, 20/40/20 tick Title phases and a 60 second Announcement with paired Title and Actionbar. The importer warned about retired CombatLogX and duplicate-packet settings. |
| Fifteen top-first lines and the tagged SQLite schema | A player with `scoreboard_toggled = 0` received no Sidebar before toggling. A player with no row saw First through Last with scores 14 to 0, blanks at positions 2 and 14 and identical labels at 3 and 4. Both used `/tm toggle sidebar`. After editing the end labels and restarting, only the previously hidden player saw the edited design. Both received the returning Welcome. The source database was byte-identical and its backup had the same SQL dump. |
| Older split installation | Loaded `advanced.yml`, `placeholder.yml`, `hooks.yml`, `announcer.yml` and `scoreboard.yml` in place. The bottom-first block displayed Top, blank, Repeat, Repeat, Bottom with scores 4 to 0 both before conversion and after restart. Apply matched the preview and saved the original as `.backup-1` alongside the existing `.backup`. |
| Optional JSON state and a rejected write | Both sources and their backups matched. SQLite retained the previous Announcement choice and `tm countdown status gate` reported a paused 49 ticks out of 100 on both starts. A temporary SQLite trigger rejected one preference write. Diagnostics reported degraded storage, one accepted, zero committed and one failed preference. The database passed its integrity check. |

## Repeat the automated checks

From the repository root with the release JDK, run the following. The two suites recorded 543 Bukkit tests and 741 HUD tests with no failures, errors or skips.

```sh
./gradlew preparePluginReleaseJar :apps:bukkit-plugin:checkPackagedSqlite
./gradlew --no-build-cache :apps:bukkit-plugin:cleanTest :testing:hud-simulation:cleanTest \
  :apps:bukkit-plugin:test :testing:hud-simulation:test
jar=build/release-assets/TitleManager-3.0.0-SNAPSHOT.jar
git show 2.3.6:src/main/resources/config.yml | cmp - apps/bukkit-plugin/src/test/resources/config-2.3.6.yml
find skills/titlemanager-minecraft-config/examples -name '*.yml' -exec dirname {} \; |
  sort -u | while read -r dir; do
    java -jar "$jar" "$dir" --server-version=1.21.11 --json || exit 1
  done
```

All 29 example directories passed, including six [complete designs](../skills/titlemanager-minecraft-config/examples/designs). Two examples warned about a missing dispatch settings provider and a Health alias shadowing a built-in value.

- [CLI fixtures](../apps/bukkit-plugin/src/test/kotlin/ValidatorCliTest.kt) cover read-only previews, repeat application and conflicts. The packaged CLI rejected all four pairs of populated alternate filenames without writes. Sidebar, Welcome, Announcement, placeholder and text conversions matched their previews. Split Welcome sources survived creation of the unified file. Unused scripts produced guidance and stayed intact. An unresolved call identified the Player list header and missing animation.
- [Sidebar delivery](../testing/hud-simulation/src/test/kotlin/SidebarDeliveryTest.kt) checks disabled worlds. [Legacy imports](../testing/hud-simulation/src/test/kotlin/LegacyImportScenarioTest.kt) and [duration checks](../testing/hud-simulation/src/test/kotlin/DurationScenarioTest.kt) distinguish elapsed seconds from server ticks at 10 TPS.
- [Recovery tests](../apps/bukkit-plugin/src/test/kotlin/StorageRecoveryTest.kt) kill separate JVMs during import and pending writes. They check retry, rollback and graceful drain for preferences, Welcome history, Announcement history and Countdowns. [Lifecycle tests](../apps/bukkit-plugin/src/test/kotlin/TitleManagerPluginLifecycleTest.kt) exercise previously migrated databases, failed copies and save diagnostics. The Paper starts used normal shutdowns.
