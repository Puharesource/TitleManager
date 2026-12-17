package dev.tarkan.titlemanager.bukkit.context

import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class ActionbarAnimationMode {
    @SerialName("loop") LOOP,
    @SerialName("hold") HOLD
}

sealed interface ActionbarLifetime {
    data object Native : ActionbarLifetime
    data object Persistent : ActionbarLifetime
    enum class Expiration { CLEAR, FADE }

    data class Timed(val duration: TitleManagerDuration, val expiration: Expiration = Expiration.CLEAR) : ActionbarLifetime
}
