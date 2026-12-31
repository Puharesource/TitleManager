package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.minecraft.authoring.ResolvedWelcomes
import dev.tarkan.titlemanager.minecraft.hud.welcome.Welcome
import dev.tarkan.titlemanager.selection.SelectionEntry
import dev.tarkan.titlemanager.selection.SelectionStrategy
import dev.tarkan.titlemanager.selection.SelectionWarning
import dev.tarkan.titlemanager.minecraft.authoring.WelcomeContext as DesignContext

internal class WorldWelcomes(val onJoin: WelcomeContext, val onEnter: WelcomeContext)

internal class WelcomeContext(private val design: DesignContext, adapter: MessageAdapter) {
    val path = design.path
    val enabled = design.enabled
    private val selection = SelectionStrategy.valueOf(design.selection.name)
    private val avoidRepeats = design.avoidRepeats
    private val entries = design.variants.map { (id, variant) -> SelectionEntry(id, adapter.display(variant.message), variant.weight) }
    val welcome = Welcome(entries, selection, avoidRepeats)

    // Keep unavailable identifiers in the selector's history across temporary disablement.
    fun isEnabled(entry: SelectionEntry<DisplayMessage>) = design.variants.getValue(entry.id).enabled
    val enabledEntries = entries.filter(::isEnabled)

    fun warning(warning: SelectionWarning) = "welcome.yml: $path: ${warning.message} Set avoidRepeats: false for proportional selection."

    val weightWarning = if (selection == SelectionStrategy.WEIGHTED && avoidRepeats &&
        enabledEntries.size == 2 && enabledEntries[0].weight != enabledEntries[1].weight
    ) {
        warning(SelectionWarning.INEFFECTIVE_WEIGHTS)
    } else {
        null
    }
}

internal class WelcomeCatalog(design: ResolvedWelcomes, bars: BossBarsConfiguration, adapter: MessageAdapter) {
    val text = design.authored.flatMap { it.configuredText() }
    val bossBars = design.authored.mapNotNull { it.bossBar?.definition?.display("${it.path}.bossBar") }
    val textFormat = design.textFormat?.let { TextFormat.valueOf(it.name) }
    val actionbarTextFormat = design.actionbarTextFormat?.let { TextFormat.valueOf(it.name) }
    val default = WelcomeContext(design.default, adapter)
    val firstJoin = if (design.firstJoin === design.default) default else WelcomeContext(design.firstJoin, adapter)
    val worlds = design.worlds.mapValues { (_, world) ->
        val join = WelcomeContext(world.onJoin, adapter)
        WorldWelcomes(join, if (world.onEnter === world.onJoin) join else WelcomeContext(world.onEnter, adapter))
    }

    private val enabledContexts = buildSet {
        add(default)
        add(firstJoin)
        for (world in worlds.values) {
            add(world.onJoin)
            add(world.onEnter)
        }
    }.filter { it.enabled }

    val enabledMessages = enabledContexts.flatMap { context -> context.enabledEntries.map { it.value } }
    val warnings = buildList {
        enabledContexts.mapNotNullTo(this) { it.weightWarning }
        if (!bars.acceptsRequests && enabledMessages.any { it.bossBar != null }) {
            add("welcome.yml: Boss bars are disabled in boss-bars.yml. Other Welcome displays remain available.")
        }
    }
}
