# Announcements through the installed service

Use the [compile-only API and plugin dependency](../../../platforms/bukkit/titles/README.md#use-the-installed-service). Acquire the service on the server thread in your plugin’s `onEnable`. All players and clocks belong to the active server. Optional network placeholders use the server’s existing integrations.

```kotlin
import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.bukkit.api.announcement
import dev.tarkan.titlemanager.bukkit.api.announcementSchedule
import dev.tarkan.titlemanager.selection.SelectionEntry
import dev.tarkan.titlemanager.time.TitleManagerDuration

val notices = TitleManagerServices.requireFor(plugin).announcements
val race = announcement(chat = listOf("Race"), delay = TitleManagerDuration.ticks(2))
val options = announcementSchedule(
    TitleManagerDuration.minutes(5),
    listOf(SelectionEntry("race", race, 1.0)),
)
val events = notices.register("events", options)
events.next()
```

This sends chat after two ticks, then repeats the activation every five elapsed minutes. Register the options under a different id to start a second clock with its own selection history. Closing `events` stops that schedule and its pending deliveries. The [Java and Kotlin examples](../../../docs/site/docs/developers.mdx#send-and-schedule-announcements) cover named overrides, selection and on-demand sends. The [external consumers](../../../scripts/contracts/consumer/bukkit/src/main) run against the packaged plugin.

## Resolve a design for live use or preview

Use [AnnouncementSchedule](../../../minecraft/core/src/main/kotlin/dev/tarkan/titlemanager/minecraft/announcement/AnnouncementSchedule.kt) from Core with immutable resolved entries. The installed backend uses this plan for both structured configuration and plugin registrations. A reader should resolve references and schedule defaults before constructing the plan. Preserve local IDs, order, weights, explicit zero delays, duration clocks and the difference between an omitted part and a blank rotation slot. Legacy interval seconds still count 20 server ticks per second until explicit conversion.

Call `start(now)` once per schedule, supplying saved history only when requested. Use `continueFrom(previous, now)` for a successful edit. Check `isDue(now)` on each update. Calling `next(now, hasAudience)` restarts the interval and returns one committed choice for the whole audience. Empty intervals skip selection. Overdue schedules start once after a stall. Commands and direct sends use the same resolved entry without affecting rotation.

Measure the Title and chat delay, Actionbar delay and Boss bar delay from the same activation. Capture original connections for Titles, Actionbars and chat. Capture identities for targeted Boss bars. Server-wide bars also reach late joiners. Claim a foreground only at delivery through the current player context. Keep the resulting session id so cancelling or disabling an owner preserves later replacements. See the [clock and packet scenarios](../../../testing/hud-simulation/src/test/kotlin/InstalledAnnouncementTest.kt).
