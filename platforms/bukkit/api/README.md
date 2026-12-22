# Actionbars through the installed service

See [Player lists](PLAYER_LISTS.md) for header and footer delivery.

See also [Boss bars and linked Countdowns](BOSS_BARS.md) for personal and broadcast activations.

Use the [compile-only API and plugin dependency](../../../platforms/bukkit/titles/README.md#use-the-installed-service). Acquire the service in `onEnable`. Use the current Bukkit player on the server thread. Each plugin gets its own handle. All plugins using this installed runtime share one foreground per connection.

```kotlin
import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.time.TitleManagerDuration

val manager = TitleManagerServices.requireFor(plugin)
val bars = manager.actionbars
val quest = bars.send(player, "Find the key", TitleManagerDuration.seconds(5))
manager.after(20) { quest.text = "Try the gate" }
```

A combat plugin can replace that message at any time.

```java
import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices;

var bars = TitleManagerServices.requireFor(plugin).getActionbars();
var warning = bars.showPersistent(player, "&cCombat");
// When the fight ends
warning.close();
```

The edit and the quest deadline cannot affect Combat. Closing Combat restores the player's current Background Actionbar, including changes to their world, preferences and live values. Without a background the foreground clears. A stale close is harmless. Disabling a plugin closes its sessions and releases its suspensions. Disconnect drops the connection's state. Configuration reload preserves the owner's handle and the foreground deadline.

## Choose a lifetime

- `bars.send(player, "Ready")` plays once. The last native frame fades over three seconds, including time spent suspended.
- `bars.send(player, "Ready", TitleManagerDuration.ticks(40))` follows server ticks. Use `seconds(2)` for elapsed time instead. A positive duration starts when the first frame is due. Changing `text` or calling Java's `setText` preserves the deadline.
- `bars.showPersistent(player, "Guard")` keeps the message visible. Both timed and persistent messages refresh each second even when unchanged.
- `bars.show(player, "reward")` uses the named definition in `actionbar.yml`, including its text format and clear or fade policy. Unknown IDs fail before replacement. Direct strings use the existing legacy formatting, animation and Placeholder syntax. Pass trusted templates.
- `val pause = bars.suspendFor(player)` silences all TitleManager Actionbar writes, including clears. Call `pause.close()` when the external display ends. The last release resumes the current frame. Elapsed and tick clocks keep advancing. Expired notifications stay expired.

The earlier `TitleManagerApi` calls, commands, Welcomes and Announcements use the same foreground. Use the returned handle to close your own request. The earlier `clearActionbar(player)` clears the current foreground regardless of owner. Independent runtimes cannot coordinate writes.

## Delivery and fallbacks

Run `/tm diagnostics` after delivery. Supported Paper servers use the Bukkit adapter. Spigot can fall back to the ChatMessageType API. Some versions, including 1.8.8, need direct packets. Legacy output can lose unsupported formatting. An unavailable Actionbar capability throws `UnsupportedOperationException` before replacing a foreground. An optional integration can send a chat message instead. Check that TitleManager is enabled before loading integration classes and use `TitleManagerServices.findFor(plugin)` to check registration.

[Java and Kotlin consumers](../../../scripts/contracts/consumer/bukkit/src/main) exercise the packaged service. [Packet scenarios](../../../testing/hud-simulation/src/test/kotlin/ActionbarDeliveryTest.kt) cover automatic and forced delivery, stalled playback, background restoration and suspension.

## Reuse the timing rules

The installed runtime uses [ActionbarTimeline](../../../minecraft/platform/src/commonMain/kotlin/dev/tarkan/titlemanager/minecraft/hud/actionbar/ActionbarTimeline.kt) from Minecraft Platform. Start one per display when its first frame is due. Supply elapsed milliseconds from that point. A native frame advances the logical deadline. Recording a successful delivery updates the client's visibility and refresh deadline separately.

For Welcomes, keep the first successful delivery callback on the current connection. For Announcements, claim the foreground when its part is due and close by session ID. Both use the same player context as the installed service. A design reader can replace a hidden background without restarting the foreground. Preserve the selected world, update interval, animation mode and duration clock.

See [Announcements](ANNOUNCEMENTS.md) for owner schedules and delayed deliveries.
