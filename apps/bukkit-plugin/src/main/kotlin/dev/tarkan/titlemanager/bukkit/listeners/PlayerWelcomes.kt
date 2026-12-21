package dev.tarkan.titlemanager.bukkit.listeners

import dev.tarkan.titlemanager.bukkit.configuration.DisplayMessage
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.configuration.WelcomeCatalog
import dev.tarkan.titlemanager.bukkit.configuration.WelcomeContext
import dev.tarkan.titlemanager.bukkit.context.Audience
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.storage.PlayerStorage
import dev.tarkan.titlemanager.bukkit.storage.schema.PlayerInfo
import dev.tarkan.titlemanager.minecraft.hud.welcome.WelcomeDelivery
import dev.tarkan.titlemanager.minecraft.hud.welcome.WelcomePart
import dev.tarkan.titlemanager.minecraft.hud.welcome.WelcomeVisit
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import org.bukkit.entity.Player
import java.lang.ref.WeakReference
import java.util.UUID
import kotlin.time.TimeMark

internal class PlayerWelcomes(
    private val plugin: TitleManagerPlugin,
    private val welcomes: WelcomeCatalog,
    private val storage: PlayerStorage,
    private val contexts: PlayerContextManager,
    defaultFormat: TextFormat,
) {
    private val format = welcomes.textFormat ?: defaultFormat
    private val pending = mutableMapOf<UUID, Pending>()
    private val warned = welcomes.warnings.toMutableSet()

    init {
        if (welcomes.enabledMessages.any { it.bossBar != null }) {
            val support = plugin.bossBars.supportFor(null)
            if (support.level == SupportLevel.UNAVAILABLE) plugin.hudFormatting.unavailableWelcomeBar(support.reason)
        }
    }

    fun join(player: Player) {
        val context = if (player.hasPlayedBefore()) {
            welcomes.worlds[player.world.name]?.onJoin ?: welcomes.default
        } else {
            welcomes.firstJoin
        }
        greet(player, context)
    }

    fun leave(player: Player) {
        val current = pending[player.uniqueId] ?: return
        if (current.connection.get() === player) current.cancel()
    }

    fun enter(player: Player) {
        leave(player)
        val context = welcomes.worlds[player.world.name]?.onEnter ?: return
        greet(player, context)
    }

    private fun greet(player: Player, context: WelcomeContext) {
        if (!context.enabled) return
        val start = plugin.elapsedTimeSource.markNow()
        val uuid = player.uniqueId
        val connection = contexts.current(player) ?: return
        if (plugin.server.getPlayer(uuid) !== player) return
        val preferences = storage.get(uuid)
        val actionbars = preferences.isWelcomeActionbarEnabled && !connection.actionbarSuspended
        val forced = plugin.welcomeVariant
        val visit = context.welcome.select(storage.welcomeHistory(uuid, context.path), plugin.welcomeSeed(uuid, context.path)) { entry, part ->
            if ((forced != null && entry.id != forced) || !context.isEnabled(entry)) return@select null
            eligibleDelay(entry.value, part, player, preferences, actionbars)
        } ?: run {
            if (forced != null) plugin.unavailableWelcomeVariant(forced, context.path)
            return
        }
        // Preferences can narrow a larger pool to a pair. Warn once per configuration.
        visit.warning?.let(context::warning)?.let { if (warned.add(it)) plugin.logger.warning(it) }
        pending.put(uuid, Pending(player, context.path, visit, start))?.cancel()
    }

    private fun eligibleDelay(
        message: DisplayMessage,
        part: WelcomePart,
        player: Player,
        preferences: PlayerInfo,
        actionbars: Boolean,
    ) = when (part) {
        WelcomePart.TITLE -> message.delay.takeIf {
            preferences.isWelcomeTitleEnabled && (!message.title.isNullOrBlank() || !message.subtitle.isNullOrBlank())
        }

        WelcomePart.ACTIONBAR -> message.actionbarDelay.takeIf { actionbars && message.actionbar != null }

        WelcomePart.BOSS_BAR -> message.bossBarDelay.takeIf {
            message.bossBar != null && plugin.bossBars.canWelcome(player, message.bossBar, preferences.isBossBarEnabled)
        }
    }

    // Every start and visibility callback runs on the server thread. A queued timer or
    // covered display must never keep a departed player alive or acquire a new context.
    private inner class Pending(
        player: Player,
        private val path: String,
        private val visit: WelcomeVisit<DisplayMessage>,
        private val start: TimeMark,
    ) : Runnable,
        WelcomeDelivery<DisplayMessage> {
        val connection = WeakReference(player)
        private val uuid = player.uniqueId
        private val world = player.world.uid
        private var ticks = 0L
        private val task = plugin.server.scheduler.runTaskTimer(plugin, this, 1L, 1L)

        private fun current(): PlayerContext? {
            val player = connection.get() ?: return null
            if (plugin.server.getPlayer(uuid) !== player || !player.isOnline || player.world.uid != world) return null
            return contexts.current(player)
        }

        override fun run() {
            if (!visit.advance(++ticks, start.elapsedNow().inWholeMilliseconds, this)) finish()
        }

        private fun finish() {
            task.cancel()
            pending.remove(uuid, this)
        }

        fun cancel() {
            visit.close()
            finish()
        }

        private val delivered = FirstDelivery {
            if (current() != null) visit.delivered()?.let { storage.recordWelcome(uuid, path, it) }
        }

        override fun start(message: DisplayMessage, part: WelcomePart) {
            val context = current() ?: return cancel()
            val preferences = storage.get(uuid)
            when (part) {
                WelcomePart.TITLE -> if (preferences.isWelcomeTitleEnabled) {
                    context.sendTitleAndSubtitle(
                        message.title.orEmpty(),
                        message.subtitle.orEmpty(),
                        message.timings.clientTiming(),
                        exactTiming = true,
                        format = format,
                        delivered = delivered,
                    )
                }

                WelcomePart.ACTIONBAR -> if (preferences.isWelcomeActionbarEnabled) {
                    context.sendWelcomeActionbar(checkNotNull(message.actionbar), welcomes.actionbarTextFormat ?: format, delivered)
                }

                WelcomePart.BOSS_BAR -> {
                    val bar = checkNotNull(message.bossBar)
                    if (plugin.bossBars.canWelcome(context.player, bar, preferences.isBossBarEnabled)) {
                        plugin.bossBars.announce(Audience.Personal(uuid), bar, format)?.onWelcomeVisible(delivered)
                    }
                }
            }
        }
    }

    // Animated Titles can report more than one frame. Release the visit on the first send.
    private class FirstDelivery(private var confirm: (() -> Unit)?) : () -> Unit {
        override fun invoke() {
            val action = confirm ?: return
            confirm = null
            action()
        }
    }

    fun close() {
        pending.values.toList().forEach(Pending::cancel)
    }
}
