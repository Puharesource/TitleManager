package dev.tarkan.titlemanager.bukkit.listeners

import dev.tarkan.titlemanager.bukkit.concurrency.CoroutineScopeManager
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.storage.PlayerStorage
import dev.tarkan.titlemanager.time.Timing
import org.bukkit.entity.Player
import org.bukkit.event.EventPriority
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent

/** Apply automatic displays in one pass after context creation and world rebinding. */
internal class ConfiguredDisplaysListener(
    plugin: TitleManagerPlugin,
    scopes: CoroutineScopeManager,
    settings: ConfigurationManager,
    private val contexts: PlayerContextManager,
    private val storage: PlayerStorage,
) : TitleManagerListener(plugin, scopes) {
    private val titles = settings.welcomeTitleConfiguration
    private val actionbars = settings.welcomeActionbarConfiguration
    private val welcomes = settings.welcomes?.let {
        PlayerWelcomes(plugin, it, storage, contexts, settings.advancedConfiguration.textFormat)
    }

    init {
        registerEventExecutor<PlayerJoinEvent> { applyDisplays(it.player, joining = true) }
        registerEventExecutor<PlayerChangedWorldEvent>(priority = EventPriority.MONITOR) {
            applyDisplays(it.player, joining = false)
        }
        if (welcomes != null) registerEventExecutor<PlayerQuitEvent> { welcomes.leave(it.player) }
    }

    internal fun applyDisplays(player: Player, joining: Boolean) {
        val context = contexts.getContext(player)
        if (context.awaitingPreferences) {
            if (!joining) context.enteredWorldWhileLoading = true
            return
        }
        context.setConfigPlayerList()
        if (welcomes == null) {
            splitWelcome(context, joining)
        } else {
            if (joining) welcomes.join(player) else welcomes.enter(player)
            context.setConfigActionbar()
        }
        context.setConfigScoreboard()
    }

    // Split files retain separate world mappings and delay units.
    private fun splitWelcome(context: PlayerContext, joining: Boolean) {
        val player = context.player
        val world = player.world.name
        val firstJoin = joining && !player.hasPlayedBefore()
        val title = when {
            firstJoin -> titles.firstJoin
            joining -> titles.onJoin(world)
            else -> titles.worlds[world]
        }
        if (title?.enabled == true && storage.get(player).isWelcomeTitleEnabled) {
            val timing = Timing((title.fadeIn * 50).toUInt(), (title.stay * 50).toUInt(), (title.fadeOut * 50).toUInt())
            context.sendTitleAndSubtitle(
                title.title,
                title.subtitle,
                timing,
                delay = title.delay,
                exactTiming = false,
                delivered = null,
                format = titles.textFormat,
            )
        }

        context.setConfigActionbar()
        val actionbar = when {
            firstJoin -> actionbars.firstJoin
            joining -> actionbars.onJoin(world)
            else -> actionbars.worlds[world]
        }
        if (actionbar?.enabled == true && storage.get(player).isWelcomeActionbarEnabled) {
            context.sendWelcomeActionbar(actionbar, actionbars.textFormat)
        }
    }

    fun cancelPendingVisits() {
        welcomes?.close()
    }

    override fun close() {
        cancelPendingVisits()
        super.close()
    }
}
