package dev.tarkan.titlemanager.engine.text

private val graphemes = js("new Intl.Segmenter(undefined, {granularity: 'grapheme'})")

actual fun graphemeEnds(text: String): List<Int> = buildList {
    val segments = graphemes.segment(text)[js("Symbol.iterator")]()
    while (true) {
        val next = segments.next()
        if (next.done as Boolean) break
        add((next.value.index as Int) + (next.value.segment as String).length)
    }
}
