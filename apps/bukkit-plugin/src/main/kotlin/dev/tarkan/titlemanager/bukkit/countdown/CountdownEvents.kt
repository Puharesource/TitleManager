package dev.tarkan.titlemanager.bukkit.countdown

import dev.tarkan.titlemanager.bukkit.api.CountdownAdjustEvent
import dev.tarkan.titlemanager.bukkit.api.CountdownCancelEvent
import dev.tarkan.titlemanager.bukkit.api.CountdownCompleteEvent
import dev.tarkan.titlemanager.bukkit.api.CountdownEvent
import dev.tarkan.titlemanager.bukkit.api.CountdownMilestoneEvent
import dev.tarkan.titlemanager.bukkit.api.CountdownPauseEvent
import dev.tarkan.titlemanager.bukkit.api.CountdownResetEvent
import dev.tarkan.titlemanager.bukkit.api.CountdownResumeEvent
import dev.tarkan.titlemanager.bukkit.api.CountdownStartEvent
import dev.tarkan.titlemanager.time.CountdownNotification
import dev.tarkan.titlemanager.time.CountdownSnapshot
import dev.tarkan.titlemanager.time.CountdownTransition
import org.bukkit.plugin.Plugin
import java.util.UUID

internal fun CountdownTransition.bukkitEvent(
    owner: Plugin,
    id: String,
    playerUniqueId: UUID?,
    reading: CountdownSnapshot,
): CountdownEvent = when (val change = this) {
    CountdownTransition.Start -> CountdownStartEvent(owner, id, playerUniqueId, reading)

    CountdownTransition.Reset -> CountdownResetEvent(owner, id, playerUniqueId, reading)

    CountdownTransition.Pause -> CountdownPauseEvent(owner, id, playerUniqueId, reading)

    CountdownTransition.Resume -> CountdownResumeEvent(owner, id, playerUniqueId, reading)

    CountdownTransition.Adjust -> CountdownAdjustEvent(owner, id, playerUniqueId, reading)

    CountdownNotification.Cancel -> CountdownCancelEvent(owner, id, playerUniqueId, reading)

    CountdownNotification.Complete -> CountdownCompleteEvent(owner, id, playerUniqueId, reading)

    is CountdownNotification.Milestone -> CountdownMilestoneEvent(
        owner,
        id,
        playerUniqueId,
        reading,
        change.threshold,
        change.missed,
    )
}
