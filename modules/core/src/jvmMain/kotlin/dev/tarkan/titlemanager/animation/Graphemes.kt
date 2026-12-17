package dev.tarkan.titlemanager.animation

private val grapheme = java.util.regex.Pattern.compile("\\X")

actual fun graphemeEnds(text: String): List<Int> = buildList {
    val matcher = grapheme.matcher(text)
    while (matcher.find()) add(matcher.end())
}
