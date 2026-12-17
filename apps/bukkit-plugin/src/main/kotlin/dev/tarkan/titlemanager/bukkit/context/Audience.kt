package dev.tarkan.titlemanager.bukkit.context

import java.util.UUID

internal sealed interface Audience {
    data object Server : Audience
    data class Personal(val player: UUID) : Audience
    data class Targeted(val players: Set<UUID>) : Audience

    operator fun contains(id: UUID): Boolean = when (this) {
        Server, BossBarActivations.Persistent -> true
        is Personal -> id == player
        is Targeted -> id in players
    }
}
