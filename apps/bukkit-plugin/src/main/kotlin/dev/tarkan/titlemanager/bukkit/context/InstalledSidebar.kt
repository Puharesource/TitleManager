package dev.tarkan.titlemanager.bukkit.context

import dev.tarkan.titlemanager.bukkit.concurrency.CoroutineScopeManager
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeSidebar
import dev.tarkan.titlemanager.bukkit.diagnostics.SidebarScore
import dev.tarkan.titlemanager.bukkit.diagnostics.SidebarText
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.engine.placeholder.Request
import dev.tarkan.titlemanager.engine.playback.Playback
import dev.tarkan.titlemanager.engine.text.RichStyle
import dev.tarkan.titlemanager.engine.text.RichText
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarDefinition
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarInstance
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarRow
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarState
import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import java.util.logging.Level

private val emptyText = RichText()
internal val nativeScoreStyle = RichStyle()

/** One connection and one objective. The adapter compares the final, version-specific output. */
internal class InstalledSidebar(
    private val player: Player,
    private val plugin: TitleManagerPlugin,
    private val target: RuntimeSidebar,
    private val route: String,
    private val inputs: Placeholders<Player>,
    private val scheduler: CoroutineScopeManager,
    private val convert: (RichText, String) -> Component,
) : AutoCloseable {
    private val observer = plugin.hudObserver
    private val work = observer?.session(player.name, RuntimeCapability.SIDEBAR)
    private var previous: SidebarState? = null
    private val rows = arrayOfNulls<RenderedRow>(SidebarDefinition.MAX_ROWS)

    private var closed = false
    private var wake: Job? = null
    private var current: Live? = null

    private inner class Live(definition: SidebarDefinition) {
        val start = plugin.elapsedMilliseconds()
        val playback = Playback(inputs) { _, _ ->
            observer?.lookup()
            null
        }
        var dirty = false
        val instance: SidebarInstance = definition.watch(playback, player, target.supportsCustomScores) { dirty = true }
    }

    private fun <T> observe(block: () -> T): T = if (observer != null && work != null) observer.inSession(work, block) else block()

    fun update(definition: SidebarDefinition): Support = observe {
        val next = Live(definition)
        val result = try {
            // User-supplied Content can replace or close the display while it is evaluated.
            check(!closed && player.isOnline && player.server.getPlayer(player.uniqueId) === player) { "Stale Sidebar session" }
            plugin.hudFormatting.deliveryReport {
                display(next.instance.current)
                Support(SupportLevel.FULL, route)
            }
        } catch (failure: Throwable) {
            next.instance.close()
            throw failure
        }
        current?.instance?.close()
        current = next
        schedule(next)
        result
    }

    fun changed(request: Request) {
        current?.let { refresh(it, request) }
    }

    private fun refresh(live: Live, request: Request?) = observe {
        if (live !== current || !player.isOnline || player.server.getPlayer(player.uniqueId) !== player) return@observe
        try {
            live.playback.advanceTo(plugin.elapsedMilliseconds() - live.start)
            if (request != null) live.playback.changed(player, request)
        } finally {
            // Playback retires failing fields after advancing their healthy siblings.
            if (live === current) {
                schedule(live)
                if (live.dirty) {
                    live.dirty = false
                    display(live.instance.current)
                }
            }
        }
    }

    private fun schedule(live: Live) {
        wake?.cancel()
        wake = null
        val next = live.playback.nextWakeMillis ?: return
        if (live.start > Long.MAX_VALUE - next) return
        wake = scheduler.scope.launch {
            scheduler.deadlines.await(live.start + next)
            scheduler.onMain {
                if (current === live) {
                    wake = null
                    try {
                        refresh(live, null)
                    } catch (failure: Exception) {
                        plugin.logger.log(Level.WARNING, "Cannot refresh Sidebar for ${player.name}", failure)
                    }
                }
            }
        }
    }

    override fun close() {
        closed = true
        wake?.cancel()
        wake = null
        current?.instance?.close()
        current = null
    }

    fun refreshFonts(fonts: Set<String>) = observe {
        previous?.let { display(it, fonts) }
    }

    private fun RichText.affected(fonts: Set<String>): Boolean = fonts.isNotEmpty() &&
        (style.font in fonts || children.any { it.affected(fonts) })

    private fun display(state: SidebarState, fonts: Set<String> = emptySet()) {
        observer?.render()
        state.warning?.let(plugin.hudFormatting::inlineIssue)
        val old = previous
        val size = old?.rowCount ?: 0
        // A bad font or missing Inline element alternative must fail before any visible mutation.
        val heading = if (old?.heading == state.heading && !state.heading.affected(fonts)) null else SidebarText.Styled(component(state.heading, "Sidebar heading"))
        val updates = changedRows(state, old, size, fonts)
        for (index in state.rowCount until size) {
            target.remove(index + 1)
            rows[index] = null
        }
        if (updates != null) {
            for (index in updates.indices.reversed()) {
                val row = updates[index] ?: continue
                if (!target.set(index + 1, row.text, row.score)) plugin.hudFormatting.visibleScores()
                rows[index] = row
            }
        }
        if (heading != null) target.heading(heading)
        previous = state
    }

    private fun changedRows(state: SidebarState, old: SidebarState?, size: Int, fonts: Set<String>): Array<RenderedRow?>? {
        var updates: Array<RenderedRow?>? = null
        for (row in state.rows) {
            val index = row.score
            val before = old?.rows?.getOrNull(size - index - 1)
            if (before === row && fonts.isEmpty()) continue
            val update = changedRow(row, before, rows[index], fonts) ?: continue
            if (updates == null) updates = arrayOfNulls(state.rowCount)
            updates[index] = update
        }
        return updates
    }

    private fun changedRow(row: SidebarRow, before: SidebarRow?, cached: RenderedRow?, fonts: Set<String>): RenderedRow? {
        val text = if (cached != null && before?.text == row.text && !row.text.affected(fonts)) cached.text else SidebarText.Styled(component(row.text, "Sidebar row"))
        val score = if (cached != null && before?.value == row.value && before?.custom == row.custom && row.value?.affected(fonts) != true) cached.score else score(row)
        if (cached != null && cached.text == text && cached.score == score) return null
        return RenderedRow(text, score)
    }

    private fun score(row: SidebarRow): SidebarScore {
        val value = row.value ?: return SidebarScore.Blank
        return when {
            value == emptyText -> SidebarScore.Blank
            row.custom -> SidebarScore.Fixed(component(value, "Sidebar value"))
            value.style != nativeScoreStyle -> SidebarScore.Styled(component(value, "Sidebar score").style())
            else -> SidebarScore.Native
        }
    }

    private fun component(text: RichText, field: String): Component {
        observer?.conversion()
        return convert(text, field)
    }
}
