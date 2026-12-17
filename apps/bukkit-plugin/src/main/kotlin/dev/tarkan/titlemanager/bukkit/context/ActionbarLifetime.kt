package dev.tarkan.titlemanager.bukkit.context

import dev.tarkan.titlemanager.time.TitleManagerDuration

sealed interface ActionbarLifetime {
    data object Native : ActionbarLifetime
    data object Persistent : ActionbarLifetime
    enum class Expiration { CLEAR, FADE }

    data class Timed(val duration: TitleManagerDuration, val expiration: Expiration = Expiration.CLEAR) : ActionbarLifetime
}
