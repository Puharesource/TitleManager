# Bukkit Titles

## Use the installed service

Add `dev.tarkan.titlemanager:bukkit-api` and your server API as compile-only dependencies. Keep the TitleManager libraries out of your JAR so the service and your plugin share the same classes. Declare `depend: [TitleManager]` in plugin.yml. Acquire the handle once in `onEnable`. Pass the current player and a [portable Title](../../../minecraft/platform/README.md) with tick timings on the server thread.

For an optional integration use `softdepend: [TitleManager]`. Check `server.pluginManager.isPluginEnabled("TitleManager")` before loading the class that references TitleManager. Inside that class `TitleManagerServices.findFor(plugin)` returns null when no provider registered, for example after a startup configuration error. Setting `usingConfig: false` keeps these services available.

```kotlin
import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.engine.text.richText
import dev.tarkan.titlemanager.minecraft.formatting.MinecraftText
import dev.tarkan.titlemanager.minecraft.hud.title.Title

val manager = TitleManagerServices.requireFor(plugin)
val quest = Title(MinecraftText.parse("<gold>Quest"), richText("Find the key"), 0, 60, 10)
val handle = manager.titles.show(player, quest)
plugin.logger.info(handle.support.reason)

// This replaces both lines, removing the subtitle.
val warning = manager.titles.show(player, Title(richText("Combat")))
handle.close() // Leaves Combat intact.
warning.close()
```

Java callers use the same overload and `getSupport()`.

```java
var title = new Title(new RichText("Quest"), new RichText("Find the key"), 0, 60, 10);
var manager = TitleManagerServices.requireFor(plugin);
var handle = manager.getTitles().show(player, title);
plugin.getLogger().info(handle.getSupport().getReason());
```

Import `dev.tarkan.titlemanager.engine.text.RichText` in Java. A zero fade starts at full opacity. A new explicit show restarts the clock, including for identical content. The client handles expiry. Closing an old handle or clearing an old connection leaves the replacement alone. Reacquire the player after reconnect.

The returned `TitleSession.support` reports the route and any formatting changes for this delivery. For example, on Minecraft 1.15 the recipient gets a nearby named colour and the result explains the RGB substitution. Server diagnostics deduplicate repeated warnings separately. An offline player or unavailable route fails before replacing the active session. Existing string APIs retain their parser and animation behaviour. The Minecraft Rich text overload retains its original millisecond timing and asynchronous delivery.

### Lifetimes and testing

The same plugin receives the same handle across configuration reloads. Disabling either plugin retires it. Reacquire on the next enable. Other integrations keep their own handles and Titles when a consumer stops. Disconnect ends the player's sessions.

Use `manager.after(20) { handle.close() }` to close just this Title after twenty ticks. The callback survives reload. Close its return value to cancel early. For a runtime transformation use `manager.transformations.register("tag", {}) { value, _ -> "[$value]" }`. Disable withdraws registrations and cancels outstanding callbacks. For transformations needed during startup validation, keep using `TitleManagerServices.transformations(plugin)` in `onLoad`. If you used v2 or the unbound `get` and `require` lookups, [migrate and recompile](../../../docs/pre-release-migration.md#migrate-a-236-plugin).

To test a consumer, take a `dev.tarkan.titlemanager.bukkit.api.Titles` dependency. Pass `manager.titles` in production and `dev.tarkan.titlemanager.bukkit.api.testing.TitleRecorder().titles` in a test. Keep the recorder to inspect `current(player)`. This tests replacement and closure for a Bukkit player fixture without loading TitleManager. Use the simulator to check client timing and packets.

## Choose a transport

The installed service selects Title capabilities separately from the other displays.

- On timed Bukkit servers, ordinary text uses `Player.sendTitle`. Paper can preserve component-only formatting. A legacy server may still require direct packets for its Player list even while using the native API for Titles.
- On 1.8 through 1.11, the native method cannot set timings. The installed version adapters provide direct packets. If only the untimed fallback exists, its result reports degraded timing.
- A timed Bukkit write overwrites both lines. Direct packet writers can retain one line when only the other changed. The live adapter compares converted components and keeps the original deadline. A replacement always reasserts both lines.

## Bind a connection in a separate host

Embedded construction requires [experimental opt-in](../../../docs/contracts.md#choose-an-extension-point). The installed service above is stable.

See [Arena](../../../scripts/contracts/embedded/README.md) for a complete Java plugin with private packaging, disconnect cleanup, rollback and opt-in Paper verification.

Use `dev.tarkan.titlemanager:bukkit-titles` with a server-provided Bukkit API. This small JVM artifact depends on Minecraft Platform, Text, the opt-in annotations and Kotlin. It starts no jobs and registers no services. Use one binding per connection on its execution owner. Import `dev.tarkan.titlemanager.bukkit.titles.BukkitTitles`.

```kotlin
val titles = BukkitTitles(player)
val result = titles.show(Title(richText("Ready")), player.ticksLived.toLong())
// On the owning thread when the display must be removed
titles.clear()
// On disconnect
titles.close()
```

The default route uses the timed Bukkit method on 1.12 and newer. It accepts literal text, named colours, decorations and RGB from 1.16. It rejects unsupported formatting, line breaks and literal legacy codes before sending either line. Use the second constructor with a `BukkitTitleRoute` for component conversion or specialized packet delivery. The host owns the supplied route. A stale connection returns unavailable. Closing a binding releases its references without writing a clear.

A binding is a transport. An embedding runtime must coordinate owners and release connection state. For delayed delivery, use one [PlayerQueue](../../../minecraft/platform/README.md#queue-work-for-a-player) for `titles.connection`, claim `Capabilities.titles` and call `titles.platform.titles.show(current, title, tick)` inside the session. Use `session.end` for conditional clears. Close the queue and binding on disconnect. Separate runtimes cannot detect each other's writes.

## Verification

Run `./gradlew :testing:hud-simulation:test --tests '*BukkitTitlesTest'` and [the contract checks](../../../docs/contracts.md). The [Scenarios](../../../testing/hud-simulation/src/test/kotlin/BukkitTitlesTest.kt) compare automatic and forced delivery against independent Reference packets. A live subtitle change takes five packets including the initial display on direct routes and six on Bukkit. A shadow-only change takes three total packets on 1.21.3 and six on 1.21.4. The client expires at tick nine on both. The [external Java and Kotlin examples](../../../scripts/contracts/consumer/bukkit) compile against the publication and run on MockBukkit with the packaged plugin JAR.
