package dev.tarkan.titlemanager.bukkit.command

import org.bukkit.command.BlockCommandSender
import org.bukkit.command.CommandSender
import org.bukkit.entity.Entity
import org.bukkit.entity.Player

// A malformed option may survive parameter parsing as the first word of the message.
internal fun checkBroadcastMessage(args: List<String>) {
    if (args.firstOrNull()?.startsWith('-') == true) throw CommandError("Invalid option '${args.first()}'.")
    if (args.any { it.startsWith('-') && it.substringBefore('=').lowercase() in setOf("-world", "-radius") }) {
        throw CommandError("Place targeting options before the message.")
    }
}

/** Only an unrestricted broadcast returns null. A failed selection must never widen the audience. */
internal fun CommandParameters.targets(sender: CommandSender): Collection<Player>? {
    if ("world" !in this && "radius" !in this) return null
    if (entries.count { it.name.equals("world", true) || it.name.equals("radius", true) } > 1) {
        throw CommandError("Choose -world or -radius and use it only once.")
    }
    val targets = if ("world" in this) {
        // Only the legacy Title and Actionbar syntax accepts a bare -world.
        val world = getValue("world") ?: (sender as? Player)?.world?.name ?: throw CommandError("Use -world=<name>.")
        sender.server.getWorld(world)?.players ?: throw CommandError("Unknown world '$world'.")
    } else {
        val range = getValue("radius")?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }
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
