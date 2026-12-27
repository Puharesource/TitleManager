package dev.tarkan.titlemanager.bukkit.service

import dev.tarkan.titlemanager.bukkit.api.ActionbarSession
import dev.tarkan.titlemanager.bukkit.api.ActionbarSuspension
import dev.tarkan.titlemanager.bukkit.api.Announcements
import dev.tarkan.titlemanager.bukkit.api.BossBarDisplay
import dev.tarkan.titlemanager.bukkit.api.BossBarHandle
import dev.tarkan.titlemanager.bukkit.api.BossBarOptions
import dev.tarkan.titlemanager.bukkit.api.BossBarSession
import dev.tarkan.titlemanager.bukkit.api.Sidebar
import dev.tarkan.titlemanager.bukkit.api.SidebarSession
import dev.tarkan.titlemanager.bukkit.api.TitleManagerApi
import dev.tarkan.titlemanager.bukkit.api.TitleManagerCountdown
import dev.tarkan.titlemanager.bukkit.api.TitleManagerSession
import dev.tarkan.titlemanager.bukkit.api.TitleManagerSessionType
import dev.tarkan.titlemanager.bukkit.api.TitleSession
import dev.tarkan.titlemanager.bukkit.configuration.BossBarDefinition
import dev.tarkan.titlemanager.bukkit.configuration.BossBarType
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.context.ActionbarAnimationMode
import dev.tarkan.titlemanager.bukkit.context.ActionbarLifetime
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.engine.placeholder.Request
import dev.tarkan.titlemanager.minecraft.authoring.BossBarEffects
import dev.tarkan.titlemanager.minecraft.authoring.BossBarProgress
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarDefinition
import dev.tarkan.titlemanager.minecraft.hud.title.Title
import dev.tarkan.titlemanager.text.RichText
import dev.tarkan.titlemanager.time.CountdownTiming
import dev.tarkan.titlemanager.time.DisconnectPolicy
import dev.tarkan.titlemanager.time.Timing
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.lang.ref.WeakReference
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

class DefaultTitleManagerApi internal constructor(
    private val currentContexts: () -> PlayerContextManager,
) : TitleManagerApi {
    constructor(playerContextManager: PlayerContextManager) : this({ playerContextManager })

    // Cooperating plugins may keep their service reference across /tm reload.
    private val playerContextManager get() = currentContexts()

    override fun announcements(owner: Plugin): Announcements = playerContextManager.announcer.forOwner(owner)

    override fun createCountdown(owner: Plugin, id: String, duration: TitleManagerDuration, playerUniqueId: UUID?) = createCountdown(owner, id, CountdownTiming.Relative(duration), playerUniqueId, DisconnectPolicy.CONTINUE)

    override fun createCountdown(
        owner: Plugin,
        id: String,
        timing: CountdownTiming,
        playerUniqueId: UUID?,
        onDisconnect: DisconnectPolicy,
    ) = playerContextManager.ownedCountdowns.create(owner, id, timing, playerUniqueId, onDisconnect)

    override fun bossBarSupport(player: Player?) = playerContextManager.bossBars.supportFor(player)

    override fun showBossBar(player: Player, display: BossBarDisplay): BossBarSession = connectedContext(player).showBossBar(display)

    override fun showBossBar(owner: Plugin, player: Player, id: String): BossBarHandle = playerContextManager.bossBars.show(id, player, owner)

    override fun broadcastBossBar(owner: Plugin, id: String): BossBarHandle = playerContextManager.bossBars.broadcast(id, owner)

    override fun showBossBar(owner: Plugin, player: Player, id: String, options: BossBarOptions): BossBarHandle = playerContextManager.bossBars.show(id, player, owner, options.definition())

    override fun broadcastBossBar(owner: Plugin, id: String, options: BossBarOptions): BossBarHandle = playerContextManager.bossBars.broadcast(id, owner, options.definition())

    override fun broadcastBossBar(owner: Plugin, players: Collection<Player>, id: String): BossBarHandle = playerContextManager.bossBars.broadcast(id, players, owner)

    override fun broadcastBossBar(
        owner: Plugin,
        players: Collection<Player>,
        id: String,
        options: BossBarOptions,
    ): BossBarHandle = playerContextManager.bossBars.broadcast(id, players, owner, options.definition())

    override fun showBossBar(owner: Plugin, player: Player, id: String, options: BossBarOptions, countdown: TitleManagerCountdown): BossBarHandle = playerContextManager.bossBars.show(id, player, owner, options.definition(), countdown)

    override fun broadcastBossBar(owner: Plugin, id: String, options: BossBarOptions, countdown: TitleManagerCountdown): BossBarHandle = playerContextManager.bossBars.broadcast(id, owner, options.definition(), countdown)

    override fun broadcastBossBar(
        owner: Plugin,
        players: Collection<Player>,
        id: String,
        options: BossBarOptions,
        countdown: TitleManagerCountdown,
    ): BossBarHandle = playerContextManager.bossBars.broadcast(id, players, owner, options.definition(), countdown)

    private fun BossBarOptions.definition() = BossBarDefinition(
        text = text, color = color.name, style = style.name,
        type = if (duration == null) BossBarType.CONTROLLED else BossBarType.TIMED,
        duration = duration, order = order, mandatory = mandatory,
        effects = BossBarEffects(darkenSky, playMusic, fog),
        progress = BossBarProgress(value = progress.toString()),
    )

    private fun connectedContext(player: Player): PlayerContext {
        check(player.isOnline) { "Offline Bukkit player" }
        return playerContextManager.getContext(player).also { check(it.player === player) { "Stale Bukkit player connection" } }
    }

    override fun showTitle(player: Player, title: Title): TitleSession {
        check(Bukkit.isPrimaryThread()) { "Show a Title on the server thread" }
        val context = connectedContext(player)
        val (id, result) = context.showTitle(title)
        return object : DefaultTitleManagerSession(context, TitleManagerSessionType.TITLE, id), TitleSession {
            override val support = result
        }
    }

    override fun showTitle(player: Player, title: String, subtitle: String, timing: Timing): TitleManagerSession {
        val context = connectedContext(player)
        val sessionId = context.sendTitleAndSubtitle(title, subtitle, timing)

        return DefaultTitleManagerSession(context, TitleManagerSessionType.TITLE, sessionId)
    }

    override fun showTitle(player: Player, title: RichText, timing: Timing): TitleManagerSession {
        val context = connectedContext(player)
        val sessionId = context.sendTitle(title, timing)
        return DefaultTitleManagerSession(context, TitleManagerSessionType.TITLE, sessionId)
    }

    override fun sendActionbar(player: Player, message: String): TitleManagerSession {
        val context = connectedContext(player)
        val sessionId = context.sendActionbar(message)

        return DefaultTitleManagerSession(context, TitleManagerSessionType.ACTIONBAR, sessionId)
    }

    override fun suspendActionbar(owner: Plugin, player: Player): ActionbarSuspension = connectedContext(player).suspendActionbar(owner)

    override fun showPersistentActionbar(player: Player, message: String): ActionbarSession = managedActionbar(player, message, ActionbarLifetime.Persistent)

    override fun sendActionbar(player: Player, message: String, duration: TitleManagerDuration): ActionbarSession {
        require(duration.quantity > 0) { "Use a positive Actionbar duration" }
        return managedActionbar(player, message, ActionbarLifetime.Timed(duration))
    }

    override fun showActionbar(player: Player, id: String): ActionbarSession {
        val config = connectedContext(player).actionbarConfiguration
        val definition = requireNotNull(config.messages[id]) { "Unknown Actionbar message '$id'." }
        return managedActionbar(
            player,
            definition.text,
            definition.lifetime,
            config.textFormat,
            definition.animationMode ?: ActionbarAnimationMode.LOOP,
            id,
        )
    }

    private fun managedActionbar(
        player: Player,
        message: String,
        lifetime: ActionbarLifetime,
        format: TextFormat? = TextFormat.LEGACY,
        mode: ActionbarAnimationMode = ActionbarAnimationMode.LOOP,
        id: String? = null,
    ): ActionbarSession {
        val context = connectedContext(player)
        val sessionId = context.sendActionbar(message, format = format, lifetime = lifetime, animationMode = mode, messageId = id)
        return object : DefaultTitleManagerSession(context, TitleManagerSessionType.ACTIONBAR, sessionId), ActionbarSession {
            override var text = message
                set(value) {
                    if (!isClosed && field != value && owner.get()?.updateActionbarSession(sessionId, value) == true) field = value
                }
        }
    }

    override fun setPlayerListHeaderAndFooter(player: Player, header: String, footer: String): TitleManagerSession {
        val context = connectedContext(player)
        val sessionId = context.setPlayerListHeaderAndFooter(header, footer)

        return DefaultTitleManagerSession(context, TitleManagerSessionType.PLAYER_LIST, sessionId)
    }

    override fun setSidebar(player: Player, title: String, lines: List<String>): TitleManagerSession {
        val context = connectedContext(player)
        val sessionId = context.setScoreboard(title, lines)

        return DefaultTitleManagerSession(context, TitleManagerSessionType.SIDEBAR, sessionId)
    }

    override fun setSidebar(player: Player, sidebar: Sidebar): TitleManagerSession {
        val context = connectedContext(player)
        val sessionId = context.setScoreboard(sidebar)
        return DefaultTitleManagerSession(context, TitleManagerSessionType.SIDEBAR, sessionId)
    }

    override fun setSidebar(player: Player, definition: SidebarDefinition, inputs: Placeholders<Player>): SidebarSession {
        check(Bukkit.isPrimaryThread()) { "Show a Sidebar on the server thread" }
        val context = connectedContext(player)
        val (id, result) = context.showSidebar(definition, inputs)
        return object : DefaultTitleManagerSession(context, TitleManagerSessionType.SIDEBAR, id), SidebarSession {
            override val isClosed get() = super.isClosed || owner.get()?.currentSidebar(id) == null
            private var report = result
            override val support get() = report

            override fun changed(request: Request) {
                check(Bukkit.isPrimaryThread()) { "Refresh a Sidebar on the server thread" }
                if (!isClosed) owner.get()?.currentSidebar(id)?.changed(request)
            }

            override fun update(definition: SidebarDefinition) {
                check(Bukkit.isPrimaryThread()) { "Update a Sidebar on the server thread" }
                if (!isClosed) owner.get()?.currentSidebar(id)?.let { report = it.update(definition) }
            }
        }
    }

    override fun clearTitle(player: Player) {
        val context = playerContextManager.current(player) ?: return

        context.cancelTitleJob()
        context.cancelSubtitleJob()
    }

    override fun clearActionbar(player: Player) {
        playerContextManager.current(player)?.cancelActionbarJob()
    }

    override fun clearPlayerListHeaderAndFooter(player: Player) {
        playerContextManager.current(player)?.cancelPlayerListJob()
    }

    override fun clearSidebar(player: Player) {
        playerContextManager.current(player)?.cancelScoreboardJob()
    }

    private open class DefaultTitleManagerSession(
        context: PlayerContext,
        override val type: TitleManagerSessionType,
        private val sessionId: Long,
    ) : TitleManagerSession {
        override val playerUniqueId = context.player.uniqueId

        // A retained handle must not keep the player alive after disconnect.
        protected val owner = WeakReference(context)
        private val closed = AtomicBoolean(false)
        override val isClosed: Boolean
            get() = closed.get()

        override fun close() {
            if (closed.compareAndSet(false, true)) {
                try {
                    owner.get()?.cancelSession(type, sessionId)
                } catch (failure: Throwable) {
                    closed.set(false)
                    throw failure
                }
            }
        }
    }
}
