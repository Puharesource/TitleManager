package dev.tarkan.titlemanager.bukkit.announcer

import dev.tarkan.titlemanager.bukkit.configuration.AnnouncementChatLine
import dev.tarkan.titlemanager.bukkit.configuration.AnnouncementEntry
import dev.tarkan.titlemanager.bukkit.configuration.DisplayMessage
import dev.tarkan.titlemanager.bukkit.configuration.MessageActionbar
import dev.tarkan.titlemanager.bukkit.configuration.MessageBossBar
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.context.ActionbarAnimationMode
import dev.tarkan.titlemanager.bukkit.context.Audience
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.plugin.diagnostics.RuntimeCapabilities
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.lang.ref.WeakReference

/**
 * Called at delivery time. Apply current preferences and return null for skipped displays.
 * A handle may only close its own display, even if a newer send replaced it.
 * A Boss bar uses one shared timeline. Chat is final and has no cancellation handle.
 */
internal interface AnnouncementDisplays {
    fun countdown(entry: AnnouncementEntry, format: TextFormat): AnnouncementDisplays = this
    fun title(player: Player, message: DisplayMessage): AutoCloseable?
    fun actionbar(player: Player, bar: MessageActionbar): AutoCloseable?
    fun bossBar(audience: Audience, bar: MessageBossBar, owner: Plugin): AutoCloseable?
    fun chat(player: Player, lines: List<AnnouncementChatLine>)
}

internal class BukkitAnnouncementDisplays(
    private val contexts: PlayerContextManager,
    private val format: TextFormat,
    private val capabilities: RuntimeCapabilities,
    private val inline: TextFormat = format,
    private val overrides: AnnouncementEntry? = null,
) : AnnouncementDisplays {
    override fun countdown(entry: AnnouncementEntry, format: TextFormat) = if (format == this.format || entry.text.isEmpty()) {
        this
    } else {
        BukkitAnnouncementDisplays(contexts, this.format, capabilities, format, entry)
    }

    // Only fields authored in countdowns.yml override an inherited Announcement.
    private fun sourceFormat(key: String) = if (overrides?.text?.any { it.setting.endsWith(".$key") } == true) inline else format

    // A paused or infrequent schedule must not retain a disconnected player's context.
    private fun PlayerContext.own(session: Long, cancel: (PlayerContext, Long) -> Unit): AutoCloseable {
        val context = WeakReference(this)
        return AutoCloseable { context.get()?.let { cancel(it, session) } }
    }

    override fun title(player: Player, message: DisplayMessage): AutoCloseable? {
        if (!capabilities.isAvailable(RuntimeCapability.TITLES)) return null
        val context = contexts.getContext(player)
        val timing = message.timings.clientTiming()
        val titleFormat = sourceFormat("title")
        val subtitleFormat = sourceFormat("subtitle")
        val session = when {
            message.title != null && message.subtitle != null ->
                context.sendTitleAndSubtitle(
                    message.title,
                    message.subtitle,
                    timing,
                    exactTiming = true,
                    format = titleFormat,
                    delivered = null,
                    subtitleFormat = subtitleFormat,
                )

            message.title != null -> context.sendTitle(message.title, timing, exactTiming = true, format = titleFormat)

            else -> context.sendSubtitle(requireNotNull(message.subtitle), timing, exactTiming = true, format = subtitleFormat)
        }
        return if (message.title == null) {
            context.own(session, PlayerContext::cancelSubtitleSession)
        } else {
            context.own(session, PlayerContext::cancelTitleSession)
        }
    }

    override fun actionbar(player: Player, bar: MessageActionbar): AutoCloseable? {
        if (!capabilities.isAvailable(RuntimeCapability.ACTIONBAR)) return null
        val context = contexts.getContext(player)
        val session = context.sendActionbar(
            bar.text,
            format = if (bar.reference == null) sourceFormat("actionbar.text") else bar.namedFormat,
            lifetime = bar.definition.lifetime,
            animationMode = bar.definition.animationMode ?: ActionbarAnimationMode.LOOP,
            messageId = bar.reference,
        )
        return context.own(session, PlayerContext::cancelActionbarSession)
    }

    override fun bossBar(audience: Audience, bar: MessageBossBar, owner: Plugin): AutoCloseable? {
        if (!capabilities.isAvailable(RuntimeCapability.BOSS_BAR)) return null
        return contexts.bossBars.announce(audience, bar, sourceFormat("bossBar.text"), owner)
    }

    override fun chat(player: Player, lines: List<AnnouncementChatLine>) {
        val context = contexts.getContext(player)
        for (line in lines) context.sendChatFrame(line, sourceFormat("chat[0].text"))
    }
}
