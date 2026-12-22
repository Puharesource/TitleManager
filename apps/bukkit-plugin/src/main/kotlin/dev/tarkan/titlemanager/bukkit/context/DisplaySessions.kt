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
    private val header = Field("Player list header")
    private val footer = Field("Player list footer")

    fun update(top: Component, bottom: Component) {
        val changed = header.update(top)
        if (footer.update(bottom) || changed) send(header.effective, footer.effective)
    }

    fun refreshFonts() {
        val changed = header.refreshFonts()
        if (footer.refreshFonts() || changed) send(header.effective, footer.effective)
    }

    private inner class Field(private val surface: String) {
        private var authored: Component? = null
        lateinit var effective: Component
            private set

        fun refreshFonts(): Boolean {
            val text = authored ?: return false
            return text.hasFont() && update(text, refresh = true)
        }

        fun update(text: Component, refresh: Boolean = false): Boolean {
            if (!refresh && text == authored) return false
            val result = adapt(text, surface)
            val changed = authored == null || result != effective
            authored = text
            effective = result
            return changed
        }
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
