# Minecraft time

Use `dev.tarkan.titlemanager:minecraft-time` to parse durations, format remaining time or advance a Countdown with a caller-supplied `CountdownClock`. Core and the authoring readers both expose this library. Existing `dev.tarkan.titlemanager.time` imports still work.

`TitleManagerDuration.parse("40")` and `parse("40t")` advance on server ticks. Both display two nominal seconds, but take four seconds at 10 TPS. `parse("2s")` advances on elapsed milliseconds. Absolute deadlines use epoch milliseconds. These Minecraft conventions belong here because the [clock rules](../../docs/adr/0011-preserve-the-clock-of-shared-durations.md) assume 20 ticks per second for presentation. The animation engine continues to accept host-supplied time.

This library has no scheduler or server dependency. See the [standalone consumer](../../scripts/contracts/consumer/time/src/commonMain/kotlin/TimeDemo.kt).
