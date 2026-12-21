# Boss bars through the installed service

Use the [compile-only API and plugin dependency](../../../platforms/bukkit/titles/README.md#use-the-installed-service). Acquire the service in `onEnable`. Start and control activations on the server thread. Programmatic bars work with `usingConfig: false`.

## Start a shared Countdown

```kotlin
import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.bukkit.api.bossBar
import dev.tarkan.titlemanager.time.TitleManagerDuration

val manager = TitleManagerServices.requireFor(plugin)
val race = manager.countdowns.serverWide("race", TitleManagerDuration.seconds(30))
val definition = bossBar("Gate opens in {seconds}", mandatory = true)
race.start()
val gate = manager.bossBars.broadcast("gate", definition, race)
```

Java callers can use the constructor overloads directly.

```java
import dev.tarkan.titlemanager.bukkit.api.BossBarOptions;
import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices;
import dev.tarkan.titlemanager.time.TitleManagerDuration;

var manager = TitleManagerServices.requireFor(plugin);
var race = manager.getCountdowns().serverWide("race", TitleManagerDuration.ticks(600));
race.start();
var gate = manager.getBossBars().broadcast("gate", new BossBarOptions("Gate opens in {seconds}"), race);
```

The Kotlin example runs for 30 elapsed seconds. The Java example waits for 600 server ticks, which take longer at low TPS. Use `bossBar(...)` in Kotlin to pass named or omitted arguments safely through the shaded plugin.

Pass a controlled definition without a duration and an active Countdown from the same owner. A personal Countdown can only drive a personal bar for the same player. Progress tracks the fraction remaining. The label substitutes `{seconds}` with the remaining seconds rounded up. Both update on second boundaries and clock adjustments. A stall skips obsolete seconds. Pausing preserves the bar. Completion, cancellation, reset, restart or closure ends the linked activation. Closing the bar leaves its Countdown running.

## Choose a lifetime and audience

Access the service with `val bars = manager.bossBars`.

- `bars.show(player, "offer")` uses the enabled timed or controlled definition in `boss-bars.yml`. Configured persistent bars start automatically.
- `bars.show(player, "offer", bossBar("Sale", TitleManagerDuration.seconds(5)))` temporarily covers your broadcast with the same id. Omit the duration for explicit control. Use trusted templates because text follows the configured formatting and placeholder rules.
- `bars.broadcast("offer", definition)` includes late joiners. `bars.broadcast(players, "offer", definition)` captures identities once. Reconnecting members remain eligible. Supply current player connections.
- Reusing a definition starts independent activations. Reusing the owner, id and audience replaces that activation. Closing the previous handle is harmless. Plugin disable releases every activation owned by that plugin.

## Visibility and delivery

`isActive` tracks lifetime. `isVisible(player)` reports actual delivery. Preferences and display limits can hide optional bars. Mandatory bars remain eligible. `hide(player)` excludes one viewer for this activation, including after reconnect. Hidden timers keep advancing. The last departing viewer releases the seconds subscription. A returning viewer gets the current reading. Editing text, color or progress overrides that property without restarting the run.

Use `bars.support()` or `bars.support(player)` to check the selected server's capabilities. Minecraft 1.8 lacks native Boss bars and delivery throws `UnsupportedOperationException`. Through 1.13, requesting either fog or music enables both. The service reports degraded support and explains the shared effect. Stale connections report unavailable support.

For Welcomes, record history on first visibility. For Announcements, capture targeted recipients when the audience is selected and start each part at its own deadline. Configuration readers resolve named links and reject conflicting durations before activating a display. The installed API binds directly to the supplied Countdown handle, so same-name replacements cannot inherit its subscriptions.

See the [packaged Java and Kotlin consumers](../../../scripts/contracts/consumer/bukkit/src/main) and [timed packet scenarios](../../../testing/hud-simulation/src/test/kotlin/InstalledBossBarTest.kt).
