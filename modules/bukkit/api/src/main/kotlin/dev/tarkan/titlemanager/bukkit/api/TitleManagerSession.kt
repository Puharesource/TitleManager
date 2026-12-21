package dev.tarkan.titlemanager.bukkit.api

import java.util.UUID

interface TitleManagerSession : AutoCloseable {
    val playerUniqueId: UUID
    val type: TitleManagerSessionType
    val isClosed: Boolean

    override fun close()
}

/** Changing the source text only affects the current foreground. */
interface ActionbarSession : TitleManagerSession {
    var text: String
}

/** One request for silence. Closing it twice has the same effect as closing it once. */
fun interface ActionbarSuspension : AutoCloseable {
    override fun close()
}

enum class TitleManagerSessionType {
    TITLE,
    ACTIONBAR,
    PLAYER_LIST,
    SIDEBAR,
    BOSS_BAR,
}
