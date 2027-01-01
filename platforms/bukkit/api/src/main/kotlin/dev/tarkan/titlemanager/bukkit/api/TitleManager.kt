package dev.tarkan.titlemanager.bukkit.api

import dev.tarkan.titlemanager.bukkit.api.internal.TitleManagerProvider
import dev.tarkan.titlemanager.bukkit.api.internal.api
import dev.tarkan.titlemanager.minecraft.platform.DisplayOwner
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

/** Shared across lookups and configuration reloads. Use on the server thread while your plugin is enabled. */
class TitleManager private constructor(
    internal val owner: Plugin,
    @get:JvmSynthetic internal val provider: TitleManagerProvider,
    private val slots: SessionSlots,
) {
    internal companion object {
        @JvmSynthetic
        operator fun invoke(owner: Plugin, provider: TitleManagerProvider, slots: SessionSlots) = TitleManager(owner, provider, slots)
    }

    val announcements = InstalledAnnouncements(this)
    val bossBars = BossBars(this)
    val countdowns = Countdowns(this)
    val sidebars = Sidebars(this)
    val transformations = Transformations(this)
    val actionbars = Actionbars(this)
    val playerLists = PlayerLists(this)
    val titles = Titles(
        deliver = { player, title -> track(player, api.showTitle(player, title)) },
        formatted = { player, title, subtitle, timing -> track(player, api.showTitle(player, title, subtitle, timing)) },
        literal = { player, title, timing -> track(player, api.showTitle(player, title, timing)) },
    )

    /** Run once on the main thread after this many server ticks. Close the handle to cancel early. */
    fun after(ticks: Long, task: Runnable): AutoCloseable {
        checkActive()
        require(ticks >= 0) { "Delay must be nonnegative" }
        lateinit var cleanup: AutoCloseable
        val scheduled = owner.server.scheduler.runTaskLater(
            owner,
            Runnable {
                cleanup.close()
                task.run()
            },
            ticks,
        )
        cleanup = scope.own(scheduled::cancel)
        return cleanup
    }

    internal fun <T : TitleManagerSession> track(player: Player, session: T): T = slots.track(scope, player, session)

    internal fun trackBar(player: Player, session: BossBarSession) = slots.trackBar(scope, player, session)

    internal val scope = DisplayOwner()

    internal fun checkActive() {
        check(owner.server.isPrimaryThread) { "Use TitleManager on the server thread" }
        check(!scope.isClosed && owner.isEnabled) { "TitleManager services for ${owner.name} are closed" }
    }
}
