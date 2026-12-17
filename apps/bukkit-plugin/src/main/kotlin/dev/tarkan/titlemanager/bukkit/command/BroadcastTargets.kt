package dev.tarkan.titlemanager.bukkit.command

import org.bukkit.command.BlockCommandSender
import org.bukkit.command.CommandSender
import org.bukkit.entity.Entity
import org.bukkit.entity.Player

/** Only an unrestricted broadcast returns null. A failed selection must never widen the audience. */
internal fun CommandParameters.targets(sender: CommandSender): Collection<Player>? {
    val world = getValue("world")
    val radius = getValue("radius")
    if (world == null && radius == null) return null
    if (world != null && radius != null) throw CommandError("Choose -world or -radius.")
    val targets = if (world != null) {
        sender.server.getWorld(world)?.players ?: throw CommandError("Unknown world '$world'.")
    } else {
        val range = radius?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }
            ?: throw CommandError("Use a positive radius in blocks.")
        val origin = when (sender) {
            is Entity -> sender.location
            is BlockCommandSender -> sender.block.location
            else -> throw CommandError("A radius requires a sender with a location.")
        }
        origin.world.players.filter { it.location.distance(origin) <= range }
    }
    if (targets.isEmpty()) throw CommandError("No online players in the selected area.")
    return targets
}
