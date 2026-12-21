@file:OptIn(ExperimentalJsExport::class)
@file:JvmName("SidebarContent")

package dev.tarkan.titlemanager.minecraft.hud.sidebar

import dev.tarkan.titlemanager.engine.animation.AnimationFrame
import dev.tarkan.titlemanager.engine.placeholder.Evaluation
import dev.tarkan.titlemanager.engine.playback.Content
import dev.tarkan.titlemanager.engine.playback.Playback
import dev.tarkan.titlemanager.engine.text.RichStyle
import dev.tarkan.titlemanager.engine.text.RichText
import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport
import kotlin.jvm.JvmName
import kotlin.jvm.JvmStatic

/** Preserve literal content, including styles and Inline elements. */
fun literal(text: RichText): Content {
    val frame = AnimationFrame(text, null)
    return Content { _, _ -> frame }
}

fun literal(text: String): Content = literal(RichText(text))

/** A supplied value, even an empty one, overrides score visibility and styling. */
class SidebarLine(
    val text: Content,
    val value: Content?,
    val showScore: Boolean?,
    val scoreStyle: RichStyle?,
    val fallback: Content?,
) {
    constructor(text: Content) : this(text, null, null, null, null)
    constructor(text: Content, value: Content) : this(text, value, null, null, null)
}

/** The ordering score always exists. Null value hides it. A custom value replaces it. */
@JsExport
class SidebarRow internal constructor(val text: RichText, val score: Int, val value: RichText?, val custom: Boolean)

/** Complete replacement in display order. A shorter list removes any obsolete scores. */
@JsExport
class SidebarState internal constructor(
    val heading: RichText,
    @JsExport.Ignore val rows: List<SidebarRow>,
    val customValues: Boolean,
    val warning: String?,
) {
    val rowCount get() = rows.size

    fun row(index: Int): SidebarRow = rows[index]
}

class SidebarDefinition private constructor(
    private val heading: Content,
    private val lines: List<SidebarLine>,
    private val showScores: Boolean,
    private val scoreStyle: RichStyle?,
) {
    private val modern by lazy { prepare(true) }
    private val basic by lazy { prepare(false) }

    fun frameAt(elapsedMillis: Long, inputs: Evaluation, customValues: Boolean): SidebarState {
        require(elapsedMillis >= 0)
        return layout(customValues).sample { it.frameAt(elapsedMillis, inputs).content }
    }

    /** Start at playback's current clock. Read the initial state immediately. */
    fun <C : Any> watch(playback: Playback<C>, recipient: C, customValues: Boolean, listener: SidebarListener): SidebarInstance {
        val layout = layout(customValues)
        val fields = mutableMapOf<Content, RichText>()
        val changed = mutableSetOf<Content>()
        var previous: SidebarState? = null
        val instance = SidebarInstance {
            val state = layout.sample(previous, changed, fields::getValue)
            changed.clear()
            previous = state
            state
        }
        fun bind(field: Content) {
            if (field in fields) return
            val handle = playback.watch(recipient, field) {
                fields[field] = it
                changed.add(field)
                instance.invalidate(listener)
            }
            instance.subscribe(handle)
        }
        try {
            bind(layout.heading)
            for (index in 0 until layout.rowCount) {
                val plan = layout.row(index)
                bind(plan.text)
                plan.value?.let(::bind)
            }
        } catch (failure: Throwable) {
            instance.close()
            throw failure
        }
        return instance
    }

    /** The fields a host with its own playback clock should subscribe to, in reading order. */
    fun layout(customValues: Boolean) = if (customValues) modern else basic

    private fun prepare(customValues: Boolean): SidebarLayout {
        val warnings = mutableSetOf<String>()
        val plans = lines.mapIndexed { index, line ->
            val score = lines.lastIndex - index
            val show = line.showScore ?: showScores
            val style = line.scoreStyle ?: scoreStyle
            val custom = line.value != null && customValues
            val fallback = !customValues && line.value != null
            when {
                fallback -> {
                    warnings.add("Custom values use inline text.")
                    warnings.add("Ordering scores remain visible.")
                }

                !customValues && !show -> warnings.add("Ordering scores remain visible.")

                !customValues && style != null -> warnings.add("This target cannot style Sidebar numbers.")
            }
            val numeric = when {
                custom || (customValues && !show) -> null
                customValues && style != null -> RichText(score.toString(), style)
                else -> RichText(score.toString())
            }
            if (fallback && line.fallback != null) {
                SidebarRowPlan(line.fallback, null, score, numeric, false)
            } else {
                SidebarRowPlan(line.text, line.value, score, numeric, custom)
            }
        }
        return SidebarLayout(heading, plans, customValues, warnings.takeIf { it.isNotEmpty() }?.joinToString(" "))
    }

    class Builder internal constructor(private val legacy: Boolean) {
        private var heading = literal("")
        private val lines = mutableListOf<SidebarLine>()
        private var showScores = legacy
        private var scoreStyle: RichStyle? = null

        fun heading(text: Content) = apply { heading = text }
        fun heading(text: String) = heading(literal(text))
        fun showScores(show: Boolean) = apply { showScores = show }
        fun scoreStyle(style: RichStyle) = apply { scoreStyle = style }
        fun row(line: SidebarLine) = apply { lines.add(line) }
        fun row(text: String) = row(SidebarLine(literal(text)))
        fun row(text: String, value: String) = row(SidebarLine(literal(text), literal(value)))

        fun build(): SidebarDefinition {
            require(lines.size <= MAX_ROWS) { "Sidebars support at most $MAX_ROWS lines. Lines provided: ${lines.size}." }
            return SidebarDefinition(heading, if (legacy) lines.reversed() else lines.toList(), showScores, scoreStyle)
        }
    }

    companion object {
        const val MAX_ROWS = 15

        /** Top first, scores hidden by default. */
        @JvmStatic
        fun builder() = Builder(false)

        /** Bottom first, scores visible by default. */
        @JvmStatic
        fun legacyBuilder() = Builder(true)
    }
}

class SidebarLayout internal constructor(
    val heading: Content,
    private val plans: List<SidebarRowPlan>,
    val customValues: Boolean,
    val warning: String?,
) {
    val rowCount get() = plans.size

    fun row(index: Int) = plans[index]

    internal fun sample(
        previous: SidebarState? = null,
        changed: Set<Content> = emptySet(),
        read: (Content) -> RichText,
    ): SidebarState {
        val rows = buildList {
            plans.forEachIndexed { index, plan ->
                if (previous == null || plan.text in changed || plan.value in changed) {
                    add(plan.sample(read))
                } else {
                    add(previous.rows[index])
                }
            }
        }
        return SidebarState(read(heading), rows, customValues, warning)
    }
}

/** A null numeric value hides the score. A non-custom value is appended inline. */
class SidebarRowPlan internal constructor(
    val text: Content,
    val value: Content?,
    val score: Int,
    val numeric: RichText?,
    val custom: Boolean,
) {
    internal fun sample(read: (Content) -> RichText): SidebarRow {
        val label = read(text)
        val right = value?.let(read)
        if (custom) return SidebarRow(label, score, right, true)
        val left = when {
            right == null || right == empty -> label
            label == empty -> right
            else -> RichText(children = listOf(label, space, right))
        }
        return SidebarRow(left, score, numeric, false)
    }
}

private val empty = RichText()
private val space = RichText(" ")
