package dev.tarkan.titlemanager.bukkit.api

import dev.tarkan.titlemanager.text.RichText

/** Builds a Sidebar in display order, starting at the top. */
@JvmSynthetic
inline fun sidebar(configure: Sidebar.Builder.() -> Unit): Sidebar = Sidebar.builder().apply(configure).build()

/**
 * A reusable layout. Rows are listed from top to bottom and scores are hidden by default.
 * Strings follow the server's Sidebar formatting mode, including placeholders and animations.
 * [RichText] supplies literal spans without markup, placeholder or animation expansion.
 * Inline icon sources and alternatives resolve once for the player when this layout is applied.
 */
class Sidebar private constructor(
    val title: Content,
    val rows: List<Row>,
    val showScores: Boolean,
    val scoreStyle: String?,
) {
    companion object {
        const val MAX_ROWS = 15

        @JvmStatic
        fun builder() = Builder()

        @JvmStatic
        fun rowBuilder() = RowBuilder()
    }

    sealed interface Content
    class Formatted(val source: String) : Content
    class Literal(val text: RichText) : Content

    /** A supplied value, including an empty one, takes precedence over the numeric score. */
    class Row(
        val text: Content,
        val value: Content?,
        val showScore: Boolean?,
        val scoreStyle: String?,
        val fallback: Content?,
    ) {
        // Constructor defaults would link consumers to the plugin's relocated DefaultConstructorMarker.
        constructor(text: Content) : this(text, null, null, null, null)
        constructor(text: Content, value: Content) : this(text, value, null, null, null)
    }

    class RowBuilder internal constructor() {
        private var text: Content = Formatted("")
        private var value: Content? = null
        private var showScore: Boolean? = null
        private var scoreStyle: String? = null
        private var fallback: Content? = null

        fun text(text: String) = apply { this.text = Formatted(text) }
        fun text(text: RichText) = apply { this.text = Literal(text) }
        fun value(value: String) = apply { this.value = Formatted(value) }
        fun value(value: RichText) = apply { this.value = Literal(value) }
        fun showScore(show: Boolean) = apply { showScore = show }
        fun scoreStyle(style: String) = apply { scoreStyle = style }

        /** Complete inline replacement on servers without support for custom values. */
        fun fallback(text: String) = apply { fallback = Formatted(text) }
        fun fallback(text: RichText) = apply { fallback = Literal(text) }

        fun build() = Row(text, value, showScore, scoreStyle, fallback)
    }

    class Builder internal constructor() {
        private var title: Content = Formatted("")
        private val rows = mutableListOf<Row>()
        private var showScores = false
        private var scoreStyle: String? = null

        fun title(title: String) = apply { this.title = Formatted(title) }
        fun title(title: RichText) = apply { this.title = Literal(title) }
        fun showScores(show: Boolean) = apply { showScores = show }
        fun scoreStyle(style: String) = apply { scoreStyle = style }
        fun row(row: Row) = apply { rows.add(row) }
        fun row(text: String) = row(Row(Formatted(text)))
        fun row(text: RichText) = row(Row(Literal(text)))
        fun row(text: String, value: String) = row(Row(Formatted(text), Formatted(value)))
        fun row(text: String, value: RichText) = row(Row(Formatted(text), Literal(value)))
        fun row(text: RichText, value: String) = row(Row(Literal(text), Formatted(value)))
        fun row(text: RichText, value: RichText) = row(Row(Literal(text), Literal(value)))
        fun emptyRow() = row("")

        @JvmSynthetic
        inline fun row(configure: RowBuilder.() -> Unit) = row(rowBuilder().apply(configure).build())

        /** @throws IllegalArgumentException when more than 15 rows are supplied, including blank rows. */
        fun build(): Sidebar {
            require(rows.size <= MAX_ROWS) { "Sidebars support at most $MAX_ROWS rows. Rows provided: ${rows.size}" }
            return Sidebar(title, java.util.List.copyOf(rows), showScores, scoreStyle)
        }
    }
}
