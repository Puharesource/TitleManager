package dev.tarkan.titlemanager.bukkit.context

import dev.tarkan.titlemanager.animation.TimelineAnimation
import dev.tarkan.titlemanager.bukkit.animation.HudFrame
import dev.tarkan.titlemanager.bukkit.configuration.PlayerListConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.extensions.color
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import net.kyori.adventure.text.Component
import java.util.concurrent.ConcurrentHashMap

/** One instance per active configuration. Never retain arbitrary API text or player data. */
internal class StaticHudText(
    private val plugin: TitleManagerPlugin,
    lists: PlayerListConfiguration,
    configuration: ConfigurationManager,
) {
    private val configured = buildSet {
        for (list in lists.worlds.values + lists) {
            add(list.header)
            add(list.footer)
        }
        configuration.scoreboardConfiguration.text.forEach { add(it.value) }
    }
    private val rendered = ConcurrentHashMap<String, String>()
    private val animations by lazy { ConcurrentHashMap<Pair<String, TextFormat>, TimelineAnimation<PlayerContext, HudFrame>>() }

    // Only configuration sources can enter the cache. Bind player inputs and clocks on playback.
    fun animation(source: String, format: TextFormat, compile: () -> TimelineAnimation<PlayerContext, HudFrame>) = if (source in configured) animations.computeIfAbsent(source to format) { compile() } else compile()

    // Key by immutable inputs including resolved text. Never retain a player, provider or delivery state.
    private val frames by lazy {
        object : LinkedHashMap<Pair<TextFormat, HudFrame>, Component>(128, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<TextFormat, HudFrame>, Component>?) = size > 256
        }
    }

    fun component(source: String, format: TextFormat, frame: HudFrame, render: () -> Component): Component {
        if (source !in configured || frame.hasRequests || ('%' in source && "\${" !in source)) return render()
        return synchronized(frames) { frames.getOrPut(format to frame, render) }
    }

    fun render(source: String, text: String): String {
        if (source !in configured) return format(text)
        return rendered.computeIfAbsent(source) { format(text) }
    }

    private fun format(text: String): String {
        plugin.hudObserver?.render()
        return plugin.hudFormatting.adapt(text.color())
    }
}
