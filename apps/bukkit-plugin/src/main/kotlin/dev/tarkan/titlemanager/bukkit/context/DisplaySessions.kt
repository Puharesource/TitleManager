package dev.tarkan.titlemanager.bukkit.context

import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeSidebar
import dev.tarkan.titlemanager.bukkit.diagnostics.SidebarScore
import dev.tarkan.titlemanager.bukkit.diagnostics.SidebarText
import dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi.hasFont
import net.kyori.adventure.text.Component

/** Delivery state belongs to this application, including when a resource pack changes. */
internal class PlayerListSession(
    private val adapt: (Component, String) -> Component,
    private val send: (Component, Component) -> Unit,
) {
    private var authored: Pair<Component, Component>? = null
    private var effective: Pair<Component, Component>? = null

    fun update(value: Pair<Component, Component>) {
        if (value == authored) return
        authored = value
        deliver(value)
    }

    fun refreshFonts() {
        val pair = authored ?: return
        if (pair.first.hasFont() || pair.second.hasFont()) deliver(pair)
    }

    private fun deliver(value: Pair<Component, Component>) {
        val pair = adapt(value.first, "Player list header") to adapt(value.second, "Player list footer")
        if (pair == effective) return
        send(pair.first, pair.second)
        effective = pair
    }
}

internal data class RenderedRow(val text: SidebarText, val score: SidebarScore)

internal class SidebarSession(private val target: RuntimeSidebar, private val visibleScores: () -> Unit) {
    private var title: SidebarText? = null
    private val values = mutableMapOf<Int, RenderedRow>()

    fun heading(value: SidebarText) {
        if (title == value) return
        target.heading(value)
        title = value
    }

    fun row(index: Int, value: RenderedRow) {
        if (values[index] == value) return
        if (!target.set(index, value.text, value.score)) visibleScores()
        values[index] = value
    }
}
