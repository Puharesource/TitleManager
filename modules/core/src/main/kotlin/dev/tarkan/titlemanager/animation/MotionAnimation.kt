package dev.tarkan.titlemanager.animation

import dev.tarkan.titlemanager.api.TitleManagerCoreApi
import dev.tarkan.titlemanager.time.TimedItem

private val inlineObject = Regex("<(?:sprite|head|icon):[^<>]+>")
private val formatting = Regex("[&§]x(?:[&§][0-9a-f]){6}|[&§][0-9a-fklmnor]", RegexOption.IGNORE_CASE)

private fun tokenize(source: String): List<String> = buildList {
    fun append(text: String) {
        val letters = LegacyCharacters(text)
        repeat(letters.size) { add(letters.window(it, 1)) }
    }
    var start = 0
    for (match in inlineObject.findAll(source)) {
        append(source.substring(start, match.range.first))
        add(match.value)
        start = match.range.last + 1
    }
    append(source.substring(start))
}

/** Legacy and Kotlin/JS use the same positions and colours as the component renderer. */
class MotionAnimation<C>(private val spec: MotionSpec) : TextEffect<C> {
    private val source = tokenize(spec.source)
    private val plan = MotionPlan(
        spec,
        source.mapIndexed { i, value ->
            MotionGlyph(value.replace(formatting, ""), i)
        },
    )
    private val items by lazy {
        plan.frames { line ->
            buildString {
                var previous: Int? = null
                for (glyph in line) {
                    val value = source.getOrNull(glyph.source) ?: glyph.text
                    val rgb = glyph.rgb
                    if (rgb != null && previous != rgb && !value.startsWith("<")) {
                        append(TitleManagerCoreApi.legacyRgbIntColorCode(rgb))
                        for (code in spec.style) append('&').append(code)
                        previous = rgb
                    }
                    append(value)
                    if ('&' in value || '§' in value) previous = null
                }
            }
        }.map { TimedItem(it.timing, it.item()) }
    }
    override fun cycle() = items
}
