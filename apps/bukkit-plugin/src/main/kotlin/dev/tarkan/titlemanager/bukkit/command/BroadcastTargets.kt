package dev.tarkan.titlemanager.bukkit.command

import org.bukkit.command.BlockCommandSender
import org.bukkit.command.CommandSender
import org.bukkit.entity.Entity
import org.bukkit.entity.Player

private val literalPrefix = Regex("""-(?:[0-9]+(?:\.[0-9]+)?)?""")

internal fun String.looksLikeOption() = startsWith('-') && !literalPrefix.matches(this)

private fun CommandSender.origin() = when (this) {
    is Entity -> location
    is BlockCommandSender -> block.location
    else -> null
}

internal fun CommandParameters.scopeOptions(sender: CommandSender): List<String> = when {
    "world" in this || "radius" in this -> emptyList()
    sender.origin() == null -> listOf("-world")
    else -> listOf("-world", "-radius")
}

// A malformed option may survive parameter parsing as the first word of the message.
internal fun checkBroadcastMessage(args: List<String>) {
    if (args.firstOrNull()?.looksLikeOption() == true) throw CommandError("Invalid option '${args.first()}'.")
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
        val origin = sender.origin() ?: throw CommandError("A radius requires a sender with a location.")
        origin.world.players.filter { it.location.distance(origin) <= range }
    }
    if (targets.isEmpty()) throw CommandError("No online players in the selected area.")
    return targets
}
