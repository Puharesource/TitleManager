package dev.tarkan.titlemanager.animation

/** Exclusive UTF-16 offsets of complete, visible characters, including combining sequences. */
expect fun graphemeEnds(text: String): List<Int>

private val codes = Regex("""[&§]x(?:[&§][0-9a-f]){6}|[&§][0-9a-fklmnor]""", RegexOption.IGNORE_CASE)

/** Segment visible text across formatting changes, retaining offsets into the original source. */
class LegacyCharacters(private val source: String) {
    private val ends: List<Int>
    private val styles: List<String>
    val size get() = ends.size

    init {
        var active = ""
        val offsets = mutableListOf<Int>()
        val inherited = mutableListOf<String>()
        val plain = buildString {
            var index = 0
            while (index < source.length) {
                val code = if (source[index] in "&§") codes.matchAt(source, index)?.value else null
                if (code != null) {
                    active = when (code[1].lowercaseChar()) {
                        in 'k'..'o' -> if (code in active) active else active + code
                        else -> code
                    }
                    index += code.length
                } else {
                    append(source[index++])
                    offsets.add(index)
                    inherited.add(active)
                }
            }
        }
        val boundaries = graphemeEnds(plain)
        ends = boundaries.map { offsets[it - 1] }
        styles = boundaries.map { inherited[it - 1] }
    }

    fun prefix(count: Int) = when (count) {
        0 -> ""
        size -> source
        else -> source.substring(0, ends[count - 1])
    }

    fun window(start: Int, width: Int): String = buildString {
        if (size == 0 || width <= 0) return@buildString
        require(start in 0 until size)
        var from = start
        var left = width
        while (left > 0) {
            val count = minOf(left, size - from)
            if (from > 0) {
                append(styles[from - 1])
            } else if (isNotEmpty() && styles.last().isNotEmpty()) {
                append("&r")
            }
            append(source, if (from == 0) 0 else ends[from - 1], ends[from + count - 1])
            left -= count
            from = 0
        }
    }
}
