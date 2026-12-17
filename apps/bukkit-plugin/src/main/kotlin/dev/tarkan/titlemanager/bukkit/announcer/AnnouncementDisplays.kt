package dev.tarkan.titlemanager.bukkit.announcer

import dev.tarkan.titlemanager.bukkit.configuration.AnnouncementChatLine
import dev.tarkan.titlemanager.bukkit.configuration.DisplayMessage
import dev.tarkan.titlemanager.bukkit.configuration.MessageActionbar
import dev.tarkan.titlemanager.bukkit.configuration.MessageBossBar
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.context.ActionbarAnimationMode
import dev.tarkan.titlemanager.bukkit.context.BossBarActivations.Audience
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilities
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import java.lang.ref.WeakReference
import java.util.UUID
import org.bukkit.entity.Player

internal sealed interface AnnouncementAudience {
    data object Server : AnnouncementAudience
    data class Personal(val player: UUID) : AnnouncementAudience
    data class Targeted(val players: Set<UUID>) : AnnouncementAudience

    operator fun contains(id: UUID): Boolean = when (this) {
        Server -> true
        is Personal -> id == player
        is Targeted -> id in players
    }
}

internal fun interface AnnouncementActivation {
    fun cancel(): Boolean
}

/**
 * Called at delivery time. Apply current preferences and return null for skipped displays.
 * A handle may only close its own display, even if a newer send replaced it.
 * A Boss bar uses one shared timeline. Chat is final and has no cancellation handle.
 */
internal interface AnnouncementDisplays {
    fun title(player: Player, message: DisplayMessage): AutoCloseable?
    fun actionbar(player: Player, bar: MessageActionbar): AutoCloseable?
    fun bossBar(audience: AnnouncementAudience, bar: MessageBossBar): AutoCloseable?
    fun chat(player: Player, lines: List<AnnouncementChatLine>)
}

internal class BukkitAnnouncementDisplays(
    private val contexts: PlayerContextManager,
    private val format: TextFormat,
    private val capabilities: RuntimeCapabilities
) : AnnouncementDisplays {
    // A paused or infrequent schedule must not retain a disconnected player's context.
    private fun PlayerContext.own(session: Long, cancel: (PlayerContext, Long) -> Unit): AutoCloseable {
        val context = WeakReference(this)
        return AutoCloseable { context.get()?.let { cancel(it, session) } }
    }

    override fun title(player: Player, message: DisplayMessage): AutoCloseable? {
        if (!capabilities.isAvailable(RuntimeCapability.TITLES)) return null
        val context = contexts.getContext(player)
        val timing = message.timings.clientTiming()
        val session = when {
            message.title != null && message.subtitle != null ->
                context.sendTitleAndSubtitle(message.title, message.subtitle, timing, exactTiming = true, format = format)
            message.title != null -> context.sendTitle(message.title, timing, exactTiming = true, format = format)
            else -> context.sendSubtitle(requireNotNull(message.subtitle), timing, exactTiming = true, format = format)
        }
        return if (message.title == null) context.own(session, PlayerContext::cancelSubtitleSession)
            else context.own(session, PlayerContext::cancelTitleSession)
    }

    override fun actionbar(player: Player, bar: MessageActionbar): AutoCloseable? {
        if (!capabilities.isAvailable(RuntimeCapability.ACTIONBAR)) return null
        val context = contexts.getContext(player)
        val session = context.sendActionbar(
            bar.text,
            format = if (bar.reference == null) format else bar.namedFormat,
            lifetime = bar.definition.lifetime,
            animationMode = bar.definition.animationMode ?: ActionbarAnimationMode.LOOP,
            messageId = bar.reference
        )
        return context.own(session, PlayerContext::cancelActionbarSession)
    }

    override fun bossBar(audience: AnnouncementAudience, bar: MessageBossBar): AutoCloseable? {
        if (!capabilities.isAvailable(RuntimeCapability.BOSS_BAR)) return null
        val recipients = when (audience) {
            AnnouncementAudience.Server -> Audience.Server
            is AnnouncementAudience.Personal -> Audience.Personal(audience.player)
            is AnnouncementAudience.Targeted -> Audience.Targeted(audience.players)
        }
        return contexts.bossBars.announce(recipients, bar, format)
    }

    override fun chat(player: Player, lines: List<AnnouncementChatLine>) {
        val context = contexts.getContext(player)
        for (line in lines) context.sendChatFrame(line, format)
    }
}
