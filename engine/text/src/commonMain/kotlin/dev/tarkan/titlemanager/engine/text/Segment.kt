package dev.tarkan.titlemanager.engine.text

/** Exclusive UTF-16 offsets of complete graphemes, including combining sequences. */
expect fun graphemeEnds(text: String): List<Int>

internal fun List<RichText>.segment(): List<RichText> = buildList {
    var start = 0
    for ((index, span) in this@segment.withIndex()) {
        if (span.element == null) continue
        if (index > start) addText(this@segment.subList(start, index))
        add(span)
        start = index + 1
    }
    if (start < this@segment.size) addText(this@segment.subList(start, this@segment.size))
}

// Segment all adjacent text together. Walk the two sorted sets of boundaries once
// so a style change inside a grapheme survives even when it splits a joined emoji.
private fun MutableList<RichText>.addText(spans: List<RichText>) {
    val text = spans.joinToString("") { it.text }
    var index = 0
    var runEnd = spans.first().text.length
    var offset = 0
    fun part(end: Int): RichText {
        if (offset == runEnd) runEnd += spans[++index].text.length
        val limit = minOf(runEnd, end)
        val piece = RichText(text.substring(offset, limit), spans[index].style)
        offset = limit
        return piece
    }
    for (end in graphemeEnds(text)) {
        val first = part(end)
        if (offset == end) {
            add(first)
        } else {
            val parts = mutableListOf(first)
            while (offset < end) parts.add(part(end))
            add(RichText(children = parts))
        }
    }
}
