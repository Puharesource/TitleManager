package dev.tarkan.titlemanager.bukkit.context

import dev.tarkan.titlemanager.bukkit.api.Sidebar
import dev.tarkan.titlemanager.bukkit.configuration.PlayerListConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.ScoreboardConfiguration
import dev.tarkan.titlemanager.bukkit.extensions.color
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import java.util.concurrent.ConcurrentHashMap

/** One instance per active configuration. Never retain arbitrary API text or player data. */
internal class StaticHudText(
    private val plugin: TitleManagerPlugin,
    lists: PlayerListConfiguration,
    sidebars: ScoreboardConfiguration
) {
    private val configured = buildSet {
        for (list in lists.worlds.values + lists) {
            add(list.header)
            add(list.footer)
        }
        for (sidebar in sidebars.worlds.values + sidebars) {
            add(sidebar.title)
            for (row in sidebar.layout.lines) {
                for (field in listOf(row.text, row.value, row.fallback)) {
                    if (field is Sidebar.Formatted) add(field.source)
                }
            }
        }
    }
    private val rendered = ConcurrentHashMap<String, String>()

    fun render(source: String, text: String): String {
        if (source !in configured) return format(text)
        return rendered.computeIfAbsent(source) { format(text) }
    }

    private fun format(text: String): String {
        plugin.hudObserver?.render()
        return plugin.hudFormatting.adapt(text.color())
    }
}
