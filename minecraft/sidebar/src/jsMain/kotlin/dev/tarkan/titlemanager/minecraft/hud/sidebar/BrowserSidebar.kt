@file:OptIn(ExperimentalJsExport::class)

package dev.tarkan.titlemanager.minecraft.hud.sidebar

import dev.tarkan.titlemanager.engine.placeholder.Evaluation
import dev.tarkan.titlemanager.engine.playback.BrowserContent
import dev.tarkan.titlemanager.engine.playback.ReactivePlayback
import dev.tarkan.titlemanager.engine.text.RichStyle

@JsExport
external interface SidebarRowOptions {
    val text: BrowserContent
    val value: BrowserContent?
    val showScore: Boolean?
    val scoreStyle: RichStyle?
    val fallback: BrowserContent?
}

@JsExport
@JsName("SidebarDefinition")
class BrowserSidebar(
    heading: BrowserContent,
    rows: Array<SidebarRowOptions>,
    legacy: Boolean = false,
    showScores: Boolean = legacy,
    scoreStyle: RichStyle? = null,
) {
    private val definition: SidebarDefinition

    init {
        val builder = if (legacy) SidebarDefinition.legacyBuilder() else SidebarDefinition.builder()
        builder.heading(heading.definition).showScores(showScores)
        if (scoreStyle != null) builder.scoreStyle(scoreStyle)
        for (row in rows) {
            builder.row(
                SidebarLine(
                    row.text.definition,
                    row.value?.definition,
                    row.showScore,
                    row.scoreStyle,
                    row.fallback?.definition,
                ),
            )
        }
        definition = builder.build()
    }

    fun frameAt(elapsedMillis: Double, inputs: Evaluation, customValues: Boolean): SidebarState {
        require(js("Number").isSafeInteger(elapsedMillis) as Boolean) { "Use safe integer milliseconds." }
        return definition.frameAt(elapsedMillis.toLong(), inputs, customValues)
    }

    fun <C : Any> watch(playback: ReactivePlayback<C>, recipient: C, customValues: Boolean, changed: () -> Unit): BrowserSidebarInstance {
        val instance = definition.watch(playback.playback, recipient, customValues, changed)
        return BrowserSidebarInstance(instance)
    }
}

@JsExport
@JsName("SidebarInstance")
class BrowserSidebarInstance internal constructor(private val instance: SidebarInstance) {
    val current get() = instance.current

    fun close() = instance.close()
}
