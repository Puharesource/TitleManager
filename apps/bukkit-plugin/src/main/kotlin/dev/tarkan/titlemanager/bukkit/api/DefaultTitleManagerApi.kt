package dev.tarkan.titlemanager.bukkit.api

import com.charleskorn.kaml.YamlPath
import com.charleskorn.kaml.YamlScalar
import dev.tarkan.titlemanager.bukkit.configuration.BossBarDefinition
import dev.tarkan.titlemanager.bukkit.configuration.BossBarEffects
import dev.tarkan.titlemanager.bukkit.configuration.BossBarType
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.context.ActionbarAnimationMode
import dev.tarkan.titlemanager.bukkit.context.ActionbarLifetime
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.text.RichText
import dev.tarkan.titlemanager.time.TitleManagerDuration
import dev.tarkan.titlemanager.time.Timing
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

class DefaultTitleManagerApi internal constructor(
    private val currentContexts: () -> PlayerContextManager
) : TitleManagerApi {
    constructor(playerContextManager: PlayerContextManager) : this({ playerContextManager })

    // Cooperating plugins may keep their service reference across /tm reload.
    private val playerContextManager get() = currentContexts()

    override fun announcements(owner: Plugin): Announcements =
        playerContextManager.announcer.forOwner(owner)

    override fun createCountdown(owner: Plugin, id: String, duration: TitleManagerDuration, playerUniqueId: UUID?) =
        playerContextManager.ownedCountdowns.create(owner, id, duration, playerUniqueId)

    override fun showBossBar(player: Player, display: BossBarDisplay): BossBarSession =
        playerContextManager.getContext(player).showBossBar(display)

    override fun showBossBar(owner: Plugin, player: Player, id: String): BossBarHandle =
        playerContextManager.bossBars.show(id, player, owner)

    override fun broadcastBossBar(owner: Plugin, id: String): BossBarHandle =
        playerContextManager.bossBars.broadcast(id, owner)

    override fun showBossBar(owner: Plugin, player: Player, id: String, options: BossBarOptions): BossBarHandle =
        playerContextManager.bossBars.show(id, player, owner, options.definition())

    override fun broadcastBossBar(owner: Plugin, id: String, options: BossBarOptions): BossBarHandle =
        playerContextManager.bossBars.broadcast(id, owner, options.definition())

    override fun broadcastBossBar(owner: Plugin, players: Collection<Player>, id: String): BossBarHandle =
        playerContextManager.bossBars.broadcast(id, players, owner)

    override fun broadcastBossBar(
        owner: Plugin, players: Collection<Player>, id: String, options: BossBarOptions
    ): BossBarHandle = playerContextManager.bossBars.broadcast(id, players, owner, options.definition())

    private fun BossBarOptions.definition() = BossBarDefinition(
        text = text, color = color.name, style = style.name,
        type = if (duration == null) BossBarType.CONTROLLED else BossBarType.TIMED,
        duration = duration, order = order, mandatory = mandatory,
        effects = BossBarEffects(darkenSky, playMusic, fog),
        progress = YamlScalar(progress.toString(), YamlPath.root)
    )

    override fun showTitle(player: Player, title: String, subtitle: String, timing: Timing): TitleManagerSession {
        val context = playerContextManager.getContext(player)
        val sessionId = context.sendTitleAndSubtitle(title, subtitle, timing)

        return DefaultTitleManagerSession(player.uniqueId, TitleManagerSessionType.TITLE) {
            context.cancelTitleSession(sessionId)
        }
    }

    override fun showTitle(player: Player, title: RichText, timing: Timing): TitleManagerSession {
        val context = playerContextManager.getContext(player)
        val sessionId = context.sendTitle(title, timing)
        return DefaultTitleManagerSession(player.uniqueId, TitleManagerSessionType.TITLE) {
            context.cancelTitleSession(sessionId)
        }
    }

    override fun sendActionbar(player: Player, message: String): TitleManagerSession {
        val context = playerContextManager.getContext(player)
        val sessionId = context.sendActionbar(message)

        return DefaultTitleManagerSession(player.uniqueId, TitleManagerSessionType.ACTIONBAR) {
            context.cancelActionbarSession(sessionId)
        }
    }

    override fun suspendActionbar(owner: Plugin, player: Player): ActionbarSuspension =
        playerContextManager.getContext(player).suspendActionbar(owner)

    override fun showPersistentActionbar(player: Player, message: String): ActionbarSession =
        managedActionbar(player, message, ActionbarLifetime.Persistent)

    override fun sendActionbar(player: Player, message: String, duration: TitleManagerDuration): ActionbarSession {
        require(duration.quantity > 0) { "Use a positive Actionbar duration" }
        return managedActionbar(player, message, ActionbarLifetime.Timed(duration))
    }

    override fun showActionbar(player: Player, id: String): ActionbarSession {
        val config = playerContextManager.getContext(player).actionbarConfiguration
        val definition = requireNotNull(config.messages[id]) { "Unknown Actionbar message '$id'." }
        return managedActionbar(
            player, definition.text, definition.lifetime, config.textFormat,
            definition.animationMode ?: ActionbarAnimationMode.LOOP, id
        )
    }

    private fun managedActionbar(
        player: Player, message: String, lifetime: ActionbarLifetime,
        format: TextFormat? = TextFormat.LEGACY, mode: ActionbarAnimationMode = ActionbarAnimationMode.LOOP,
        id: String? = null
    ): ActionbarSession {
        val context = playerContextManager.getContext(player)
        val sessionId = context.sendActionbar(message, format = format, lifetime = lifetime, animationMode = mode, messageId = id)
        return object : DefaultTitleManagerSession(player.uniqueId, TitleManagerSessionType.ACTIONBAR, {
            context.cancelActionbarSession(sessionId)
        }), ActionbarSession {
            override var text = message
                set(value) {
                    if (!isClosed && field != value && context.updateActionbarSession(sessionId, value)) field = value
                }
        }
    }

    override fun setPlayerListHeaderAndFooter(player: Player, header: String, footer: String): TitleManagerSession {
        val context = playerContextManager.getContext(player)
        val sessionId = context.setPlayerListHeaderAndFooter(header, footer)

        return DefaultTitleManagerSession(player.uniqueId, TitleManagerSessionType.PLAYER_LIST) {
            context.cancelPlayerListSession(sessionId)
        }
    }

    override fun setSidebar(player: Player, title: String, lines: List<String>): TitleManagerSession {
        val context = playerContextManager.getContext(player)
        val sessionId = context.setScoreboard(title, lines)

        return DefaultTitleManagerSession(player.uniqueId, TitleManagerSessionType.SIDEBAR) {
            context.cancelScoreboardSession(sessionId)
        }
    }

    override fun setSidebar(player: Player, sidebar: Sidebar): TitleManagerSession {
        val context = playerContextManager.getContext(player)
        val sessionId = context.setScoreboard(sidebar)
        return DefaultTitleManagerSession(player.uniqueId, TitleManagerSessionType.SIDEBAR) {
            context.cancelScoreboardSession(sessionId)
        }
    }

    override fun clearTitle(player: Player) {
        val context = playerContextManager.getContext(player)

        context.cancelTitleJob()
        context.cancelSubtitleJob()
    }

    override fun clearActionbar(player: Player) {
        playerContextManager.getContext(player).cancelActionbarJob()
    }

    override fun clearPlayerListHeaderAndFooter(player: Player) {
        playerContextManager.getContext(player).cancelPlayerListJob()
    }

    override fun clearSidebar(player: Player) {
        playerContextManager.getContext(player).cancelScoreboardJob()
    }

    private open class DefaultTitleManagerSession(
        override val playerUniqueId: UUID,
        override val type: TitleManagerSessionType,
        private val closeSession: () -> Unit
    ) : TitleManagerSession {
        private val closed = AtomicBoolean(false)
        override val isClosed: Boolean
            get() = closed.get()

        override fun close() {
            if (closed.compareAndSet(false, true)) {
                closeSession()
            }
        }
    }
}
