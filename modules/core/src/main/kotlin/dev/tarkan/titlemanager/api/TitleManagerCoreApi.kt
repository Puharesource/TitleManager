@file:OptIn(ExperimentalJsExport::class)

package dev.tarkan.titlemanager.api

import dev.tarkan.titlemanager.animation.TimelineAnimation
import dev.tarkan.titlemanager.color.GradientSampler
import dev.tarkan.titlemanager.color.HslColorGradient
import dev.tarkan.titlemanager.color.LongHslColorGradient
import dev.tarkan.titlemanager.color.OklchColor
import dev.tarkan.titlemanager.color.hsl
import dev.tarkan.titlemanager.color.parseOklch
import dev.tarkan.titlemanager.color.rgb
import dev.tarkan.titlemanager.color.toOklch
import dev.tarkan.titlemanager.parser.IntermediaryAnimationPlaceholderNode
import dev.tarkan.titlemanager.parser.IntermediaryParsedAnimationLine
import dev.tarkan.titlemanager.parser.IntermediaryParser
import dev.tarkan.titlemanager.parser.IntermediaryTextNode
import dev.tarkan.titlemanager.parser.IntermediaryVariablePlaceholderNode
import dev.tarkan.titlemanager.parser.animation.AnimationParser
import dev.tarkan.titlemanager.parser.placeholder.animation.AnimationPlaceholderRegistry
import dev.tarkan.titlemanager.parser.placeholder.animation.addCoreAnimationPlaceholders
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholderRegistry
import dev.tarkan.titlemanager.time.Timing
import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport
import kotlin.js.JsName

@JsExport
class TitleManagerParseResult(
    val lines: Array<TitleManagerParsedLine>,
    val errors: Array<TitleManagerParseError>
) {
    val isSuccess: Boolean = errors.isEmpty()
}

@JsExport
class TitleManagerParsedLine(
    val lineNumber: Int,
    val fadeInMilliseconds: Double,
    val stayMilliseconds: Double,
    val fadeOutMilliseconds: Double,
    val totalMilliseconds: Double,
    val text: String,
    val nodes: Array<TitleManagerParsedNode>
)

@JsExport
class TitleManagerParsedNode(
    val type: String,
    val text: String,
    val id: String,
    val data: String?
)

@JsExport
class TitleManagerParseError(
    val lineNumber: Int,
    val line: String,
    val message: String
)

@JsExport
class TitleManagerTimelineResult(
    val frames: Array<TitleManagerTimelineFrame>,
    val errors: Array<TitleManagerParseError>,
    val isInfinite: Boolean,
    val totalMilliseconds: Double?
) {
    val isSuccess: Boolean = errors.isEmpty()
}

@JsExport
class TitleManagerTimelineFrame(
    val frameNumber: Int,
    val startMilliseconds: Double,
    val endMilliseconds: Double?,
    val fadeInMilliseconds: Double,
    val stayMilliseconds: Double,
    val fadeOutMilliseconds: Double,
    val totalMilliseconds: Double,
    val text: String
)

@JsExport
class TitleManagerLegacyTextSegment(
    val text: String,
    val color: String?,
    val bold: Boolean,
    val italic: Boolean,
    val underlined: Boolean,
    val strikethrough: Boolean,
    val obfuscated: Boolean
)

@JsExport
object TitleManagerCoreApi {
    private const val DEFAULT_MAX_INPUT_CHARACTERS = 10_000
    private const val DEFAULT_MAX_LINES = 500
    private const val DEFAULT_MAX_FRAMES = 2_000
    private const val DEFAULT_MAX_OUTPUT_CHARACTERS = 100_000

    @JsName("parseAnimationText")
    fun parseAnimationText(text: String): TitleManagerParseResult {
        return parseAnimationTextWithTimingScale(text, 1)
    }

    @JsName("parseAnimationTextWithTimingScale")
    fun parseAnimationTextWithTimingScale(text: String, timingScale: Int): TitleManagerParseResult {
        val parsedText = parseAnimationTextInternal(text, timingScale)

        return TitleManagerParseResult(parsedText.lines, parsedText.errors)
    }

    @JsName("createAnimationTimeline")
    fun createAnimationTimeline(text: String): TitleManagerTimelineResult {
        return createAnimationTimelineWithTimingScale(text, 1)
    }

    @JsName("createAnimationTimelineWithTimingScale")
    fun createAnimationTimelineWithTimingScale(text: String, timingScale: Int): TitleManagerTimelineResult {
        return createAnimationTimelineWithSafetyLimits(
            text,
            timingScale,
            DEFAULT_MAX_INPUT_CHARACTERS,
            DEFAULT_MAX_LINES,
            DEFAULT_MAX_FRAMES,
            DEFAULT_MAX_OUTPUT_CHARACTERS
        )
    }

    @JsName("createAnimationTimelineWithSafetyLimits")
    fun createAnimationTimelineWithSafetyLimits(
        text: String,
        timingScale: Int,
        maxInputCharacters: Int,
        maxLines: Int,
        maxFrames: Int,
        maxOutputCharacters: Int
    ): TitleManagerTimelineResult {
        val limits = SafetyLimits(
            maxInputCharacters = maxInputCharacters,
            maxLines = maxLines,
            maxFrames = maxFrames,
            maxOutputCharacters = maxOutputCharacters
        )
        val limitValidationError = limits.validate()
            ?: validateInputLimits(text, limits)

        if (limitValidationError != null) {
            return TitleManagerTimelineResult(emptyArray(), arrayOf(limitValidationError), false, 0.0)
        }

        val parsedText = parseAnimationTextInternal(text, timingScale)

        if (parsedText.errors.isNotEmpty()) {
            return TitleManagerTimelineResult(emptyArray(), parsedText.errors, false, 0.0)
        }

        val timeline = try {
            val animationParser = AnimationParser(
                buildVariablePlaceholderRegistry(parsedText.parsedLines),
                buildAnimationPlaceholderRegistry()
            )
            val animation = animationParser.parseAnimation(parsedText.parsedLines.toList())
            val timelineAnimation = animation as? TimelineAnimation<Unit, String>
                ?: return TitleManagerTimelineResult(
                    emptyArray(),
                    arrayOf(TitleManagerParseError(0, "", "Animation does not expose deterministic timeline frames")),
                    false,
                    0.0
                )

            timelineAnimation.singleIterationTimeline(Unit)
        } catch (exception: IllegalArgumentException) {
            return TitleManagerTimelineResult(
                emptyArray(),
                arrayOf(TitleManagerParseError(0, "", exception.message ?: "Invalid animation timeline")),
                false,
                0.0
            )
        }

        if (timeline.frames.size > limits.maxFrames) {
            return TitleManagerTimelineResult(
                emptyArray(),
                arrayOf(TitleManagerParseError(0, "", "Generated timeline has ${timeline.frames.size} frames, exceeding maxFrames ${limits.maxFrames}")),
                timeline.isInfinite,
                timeline.totalMilliseconds?.toDouble()
            )
        }

        val outputCharacters = timeline.frames.sumOf { frame -> frame.item.length }
        if (outputCharacters > limits.maxOutputCharacters) {
            return TitleManagerTimelineResult(
                emptyArray(),
                arrayOf(TitleManagerParseError(0, "", "Generated timeline has $outputCharacters output characters, exceeding maxOutputCharacters ${limits.maxOutputCharacters}")),
                timeline.isInfinite,
                timeline.totalMilliseconds?.toDouble()
            )
        }

        val frames = timeline.frames.mapIndexed { index, frame ->
            TitleManagerTimelineFrame(
                frameNumber = index + 1,
                startMilliseconds = frame.startMilliseconds.toDouble(),
                endMilliseconds = frame.endMilliseconds?.toDouble(),
                fadeInMilliseconds = frame.timing.fadeInMilliseconds.toDouble(),
                stayMilliseconds = frame.timing.stayMilliseconds.toDouble(),
                fadeOutMilliseconds = frame.timing.fadeOutMilliseconds.toDouble(),
                totalMilliseconds = frame.timing.totalMilliseconds.toDouble(),
                text = frame.item
            )
        }

        return TitleManagerTimelineResult(
            frames.toTypedArray(),
            emptyArray(),
            timeline.isInfinite,
            timeline.totalMilliseconds?.toDouble()
        )
    }

    @JsName("renderLegacyText")
    fun renderLegacyText(text: String): Array<TitleManagerLegacyTextSegment> {
        return LegacyTextRenderer.render(text)
    }

    @JsName("translateLegacyColorCodes")
    fun translateLegacyColorCodes(text: String): String {
        return LegacyTextRenderer.translateAlternateColorCodes(text)
    }

    @JsName("parseColor")
    fun parseColor(color: String): OklchColor =
        if (color.startsWith("#")) parseLegacyHexColorRgb(color).toOklch() else parseOklch(color)

    @JsName("parseColorRgb")
    fun parseColorRgb(color: String): Int =
        if (color.startsWith("#")) parseLegacyHexColorRgb(color) else parseColor(color).rgb

    /** Parse two or more hexadecimal or OKLCH stops for RGB, HSL, HSL Long, OKLCH or OKLCH Long interpolation. */
    @JsName("createGradient")
    fun createGradient(colors: Array<String>, colorSpace: String): GradientSampler {
        require(colors.size >= 2) { "A gradient requires at least two color stops" }
        fun <T> parseStop(value: String, parse: (String) -> T): T = try {
            parse(value)
        } catch (error: IllegalArgumentException) {
            throw IllegalArgumentException("Invalid color '$value'. ${error.message}", error)
        }
        return when (val mode = GradientMode.find(colorSpace)) {
            GradientMode.RGB -> LegacyTextRenderer.rgbGradient(colors)
            GradientMode.HSL, GradientMode.HSL_LONG -> {
                val stops = colors.map { parseStop(it, ::parseColorRgb).hsl }
                val gradient = if (mode == GradientMode.HSL) HslColorGradient(stops) else LongHslColorGradient(stops)
                GradientSampler { gradient.interpolate(it.toFloat()).rgb }
            }
            GradientMode.OKLCH, GradientMode.OKLCH_LONG ->
                GradientSampler.oklch(colors.map { parseStop(it, ::parseColor) }, mode == GradientMode.OKLCH_LONG)
            null -> throw IllegalArgumentException("Unknown gradient color space '$colorSpace'")
        }
    }

    @JsName("legacyColorCode")
    fun legacyColorCode(color: String): String {
        return legacyRgbIntColorCode(parseColorRgb(color))
    }

    @JsName("legacyRgbColorCode")
    fun legacyRgbColorCode(red: Int, green: Int, blue: Int): String {
        return LegacyTextRenderer.legacyRgbColorCode(red, green, blue)
    }

    @JsName("legacyRgbIntColorCode")
    fun legacyRgbIntColorCode(rgb: Int): String {
        return LegacyTextRenderer.legacyRgbIntColorCode(rgb)
    }

    @JsName("parseLegacyHexColorRgb")
    fun parseLegacyHexColorRgb(color: String): Int {
        return LegacyTextRenderer.parseLegacyHexColorRgb(color)
    }

    @JsName("formatLegacyGradient")
    fun formatLegacyGradient(data: String?): String {
        return InlineGradient(data).format()
    }

    @JsName("splitTypedLineBreak")
    fun splitTypedLineBreak(text: String, limit: Int): Array<String> {
        return text.splitTypedLineBreak(limit).toTypedArray()
    }

    private fun parseAnimationTextInternal(text: String, timingScale: Int): ParsedAnimationText {
        if (timingScale < 1) {
            return ParsedAnimationText(
                emptyArray(),
                emptyArray(),
                arrayOf(TitleManagerParseError(0, "", "timingScale must be at least 1"))
            )
        }

        val unsignedTimingScale = timingScale.toUInt()
        val parser = IntermediaryParser(unsignedTimingScale)
        val intermediaryLines = mutableListOf<IntermediaryParsedAnimationLine>()
        val parsedLines = mutableListOf<TitleManagerParsedLine>()
        val errors = mutableListOf<TitleManagerParseError>()
        var previousTiming = Timing.instant

        for ((lineIndex, line) in text.animationLines().withIndex()) {
            try {
                val parsedLine = parser.parseLine(line, previousTiming)

                intermediaryLines.add(parsedLine)
                parsedLines.add(
                    TitleManagerParsedLine(
                        lineNumber = lineIndex + 1,
                        fadeInMilliseconds = parsedLine.timing.fadeInMilliseconds.toDouble(),
                        stayMilliseconds = parsedLine.timing.stayMilliseconds.toDouble(),
                        fadeOutMilliseconds = parsedLine.timing.fadeOutMilliseconds.toDouble(),
                        totalMilliseconds = parsedLine.timing.totalMilliseconds.toDouble(),
                        text = parsedLine.text,
                        nodes = parsedLine.parse().map { node ->
                            when (node) {
                                is IntermediaryTextNode -> TitleManagerParsedNode(
                                    type = "text",
                                    text = node.text,
                                    id = "",
                                    data = null
                                )

                                is IntermediaryAnimationPlaceholderNode -> TitleManagerParsedNode(
                                    type = "animation",
                                    text = "",
                                    id = node.id,
                                    data = node.data
                                )

                                is IntermediaryVariablePlaceholderNode -> TitleManagerParsedNode(
                                    type = "variable",
                                    text = "",
                                    id = node.id,
                                    data = node.data
                                )

                                else -> TitleManagerParsedNode(
                                    type = "unknown",
                                    text = "",
                                    id = "",
                                    data = null
                                )
                            }
                        }.toTypedArray()
                    )
                )

                previousTiming = parsedLine.timing
            } catch (exception: IllegalArgumentException) {
                errors.add(
                    TitleManagerParseError(
                        lineNumber = lineIndex + 1,
                        line = line,
                        message = exception.message ?: "Invalid animation line"
                    )
                )
            }
        }

        return ParsedAnimationText(
            intermediaryLines.toTypedArray(),
            parsedLines.toTypedArray(),
            errors.toTypedArray()
        )
    }
}

private class SafetyLimits(
    val maxInputCharacters: Int,
    val maxLines: Int,
    val maxFrames: Int,
    val maxOutputCharacters: Int
) {
    fun validate(): TitleManagerParseError? {
        val invalidLimit = listOf(
            "maxInputCharacters" to maxInputCharacters,
            "maxLines" to maxLines,
            "maxFrames" to maxFrames,
            "maxOutputCharacters" to maxOutputCharacters
        ).firstOrNull { (_, value) -> value < 1 }

        return invalidLimit?.let { (name, _) ->
            TitleManagerParseError(0, "", "$name must be at least 1")
        }
    }
}

private fun validateInputLimits(text: String, limits: SafetyLimits): TitleManagerParseError? {
    if (text.length > limits.maxInputCharacters) {
        return TitleManagerParseError(
            0,
            "",
            "Input has ${text.length} characters, exceeding maxInputCharacters ${limits.maxInputCharacters}"
        )
    }

    val lineCount = text.animationLines().size
    if (lineCount > limits.maxLines) {
        return TitleManagerParseError(
            0,
            "",
            "Input has $lineCount lines, exceeding maxLines ${limits.maxLines}"
        )
    }

    return null
}

/** Split once so diagnostics and fallback text use the same boundaries as rendering. */
class InlineGradient(data: String?) {
    private val end = if (data != null && data.startsWith('[')) data.indexOf(']') else -1
    val options = if (end < 0) null else data?.substring(1, end)
    val body = data?.substring(end + 1)

    fun format(): String = if (body == null) "N/A" else LegacyTextRenderer.formatLegacyGradient(options, body)
}

private object LegacyTextRenderer {
    private val legacyColors = mapOf(
        '0' to "#000000",
        '1' to "#0000aa",
        '2' to "#00aa00",
        '3' to "#00aaaa",
        '4' to "#aa0000",
        '5' to "#aa00aa",
        '6' to "#ffaa00",
        '7' to "#aaaaaa",
        '8' to "#555555",
        '9' to "#5555ff",
        'a' to "#55ff55",
        'b' to "#55ffff",
        'c' to "#ff5555",
        'd' to "#ff55ff",
        'e' to "#ffff55",
        'f' to "#ffffff"
    )

    fun render(text: String): Array<TitleManagerLegacyTextSegment> {
        val segments = mutableListOf<TitleManagerLegacyTextSegment>()
        val currentText = StringBuilder()
        val style = LegacyTextStyle()
        var index = 0

        fun flush() {
            if (currentText.isEmpty()) {
                return
            }

            segments += style.segment(currentText.toString())
            currentText.clear()
        }

        while (index < text.length) {
            val char = text[index]
            if (!char.isLegacyControlChar() || index + 1 >= text.length) {
                currentText.append(char)
                index++
                continue
            }

            val code = text[index + 1].lowercaseChar()
            val hexColor = text.readLegacyHexColor(index)
            when {
                hexColor != null -> {
                    flush()
                    style.color = hexColor
                    style.resetFormats()
                    index += 14
                }

                code in legacyColors -> {
                    flush()
                    style.color = legacyColors.getValue(code)
                    style.resetFormats()
                    index += 2
                }

                code == 'r' -> {
                    flush()
                    style.reset()
                    index += 2
                }

                code == 'l' -> {
                    flush()
                    style.bold = true
                    index += 2
                }

                code == 'o' -> {
                    flush()
                    style.italic = true
                    index += 2
                }

                code == 'n' -> {
                    flush()
                    style.underlined = true
                    index += 2
                }

                code == 'm' -> {
                    flush()
                    style.strikethrough = true
                    index += 2
                }

                code == 'k' -> {
                    flush()
                    style.obfuscated = true
                    index += 2
                }

                else -> {
                    currentText.append(char)
                    index++
                }
            }
        }

        flush()
        return segments.toTypedArray()
    }

    fun translateAlternateColorCodes(text: String): String {
        val translated = StringBuilder(text.length)
        var index = 0

        while (index < text.length) {
            val char = text[index]
            if (char != '&' || index + 1 >= text.length) {
                translated.append(char)
                index++
                continue
            }

            val hexColor = text.readLegacyHexColor(index)
            if (hexColor != null) {
                translated.append('§').append('x')
                hexColor.drop(1).forEach { digit ->
                    translated.append('§').append(digit)
                }
                index += 14
                continue
            }

            val code = text[index + 1].lowercaseChar()
            if (code in legacyColors || code in legacyFormatCodes) {
                translated.append('§').append(code)
                index += 2
            } else {
                translated.append(char)
                index++
            }
        }

        return translated.toString()
    }

    fun legacyRgbColorCode(red: Int, green: Int, blue: Int): String {
        return encodeLegacyHexColor(RgbColor(red, green, blue))
    }

    fun legacyRgbIntColorCode(rgb: Int): String {
        return encodeLegacyHexColor(RgbColor.fromRgbInt(rgb))
    }

    fun parseLegacyHexColorRgb(color: String): Int = parseHexColor(color).toRgbInt()

    fun formatLegacyGradient(options: String?, text: String): String {
        var bold = false
        var strikethrough = false
        var underline = false
        var magic = false
        var colorSpace: GradientMode? = null
        val stops = mutableListOf<String>()
        for (item in options?.split(",") ?: listOf("#ff0000", "#00ff00")) {
            val value = item.trim()
            require(value.isNotEmpty()) { "Empty inline gradient option" }
            val mode = GradientMode.find(value)
            if (mode != null && mode.isOklch) {
                require(colorSpace == null || colorSpace == mode) { "Choose either OKLCH or OKLCH Long" }
                colorSpace = mode
                continue
            }
            when (value.lowercase()) {
                "bold" -> bold = true
                "strikethrough" -> strikethrough = true
                "underline" -> underline = true
                "magic" -> magic = true
                else -> stops += value
            }
        }

        require(stops.isNotEmpty()) { "Parameter 'colors' cannot be empty" }
        val gradient = if (colorSpace == null || stops.size == 1) {
            rgbGradient(stops.toTypedArray())
        } else {
            TitleManagerCoreApi.createGradient(stops.toTypedArray(), colorSpace.label)
        }

        val lastPoint = if (colorSpace == null) 0 else text.lastIndex - text.indices.count(text::continuesCodePoint)

        return buildString {
            var point = 0
            for (i in text.indices) {
                if (text.continuesCodePoint(i)) {
                    append(text[i])
                    continue
                }

                val position = if (colorSpace == null) {
                    // Preserve the original RGB positions, including Float rounding and the open end.
                    (i.toFloat() / text.length).toDouble()
                } else {
                    point.toDouble() / lastPoint.coerceAtLeast(1)
                }
                point++
                append(legacyRgbIntColorCode(gradient.sampleRgb(position)))

                if (bold) append("§l")
                if (strikethrough) append("§m")
                if (underline) append("§n")
                if (magic) append("§k")

                append(text[i])
            }
        }
    }

    private val legacyFormatCodes = setOf('k', 'l', 'm', 'n', 'o', 'r')

    private fun Char.isLegacyControlChar() = this == '§' || this == '&'

    private fun encodeLegacyHexColor(color: RgbColor): String {
        return buildString(14) {
            append('§').append('x')
            color.toHexString().forEach { digit ->
                append('§').append(digit)
            }
        }
    }

    private val hexadecimal = Regex("#[0-9a-fA-F]{6}")

    private fun parseHexColor(color: String): RgbColor {
        require(hexadecimal.matches(color)) { "Legacy RGB colors must use #RRGGBB syntax" }
        return RgbColor.fromRgbInt(color.substring(1).toInt(16))
    }

    fun rgbGradient(colors: Array<String>): GradientSampler {
        val stops = colors.map { RgbColor.fromRgbInt(TitleManagerCoreApi.parseColorRgb(it)) }
        return GradientSampler { stops.interpolateLegacyGradientColor(it.toFloat().singlePrecision()).toRgbInt() }
    }

    private fun List<RgbColor>.interpolateLegacyGradientColor(percentage: Float): RgbColor {
        if (percentage >= 1f) return last()

        if (size == 1) {
            return first()
        }

        if (size == 2) {
            return first().interpolate(this[1], percentage)
        }

        val scaled = ((size - 1) * percentage).singlePrecision()
        val startIndex = scaled.toInt()
        return this[startIndex].interpolate(this[startIndex + 1], scaled % 1.0f)
    }

    private fun String.readLegacyHexColor(index: Int): String? {
        if (index + 13 >= length || this[index + 1].lowercaseChar() != 'x') {
            return null
        }

        val hex = StringBuilder("#")
        var cursor = index + 2
        repeat(6) {
            if (!this[cursor].isLegacyControlChar()) {
                return null
            }

            val digit = this[cursor + 1].lowercaseChar()
            if (digit !in '0'..'9' && digit !in 'a'..'f') {
                return null
            }

            hex.append(digit)
            cursor += 2
        }

        return hex.toString()
    }
}

private data class RgbColor(
    val red: Int,
    val green: Int,
    val blue: Int
) {
    companion object {
        fun fromRgbInt(rgb: Int): RgbColor {
            return RgbColor(
                red = (rgb shr 16) and 0xff,
                green = (rgb shr 8) and 0xff,
                blue = rgb and 0xff
            )
        }
    }

    init {
        require(red in 0..255 && green in 0..255 && blue in 0..255) {
            "RGB channels must be between 0 and 255"
        }
    }

    fun toHexString(): String {
        return listOf(red, green, blue).joinToString("") { channel ->
            channel.toString(16).padStart(2, '0')
        }
    }

    fun toRgbInt(): Int = (red shl 16) or (green shl 8) or blue

    fun interpolate(end: RgbColor, percentage: Float): RgbColor {
        val remaining = (1f - percentage).singlePrecision()
        fun channel(start: Int, finish: Int): Int {
            val a = (start * remaining).singlePrecision()
            val b = (finish * percentage).singlePrecision()
            return (a + b).singlePrecision().toInt()
        }
        return RgbColor(channel(red, end.red), channel(green, end.green), channel(blue, end.blue))
    }
}

// Kotlin/JS evaluates Float expressions as doubles. Preserve the JVM's rounding at each step.
private fun Float.singlePrecision() = Float.fromBits(toBits())

private class LegacyTextStyle {
    var color: String? = null
    var bold: Boolean = false
    var italic: Boolean = false
    var underlined: Boolean = false
    var strikethrough: Boolean = false
    var obfuscated: Boolean = false

    fun reset() {
        color = null
        resetFormats()
    }

    fun resetFormats() {
        bold = false
        italic = false
        underlined = false
        strikethrough = false
        obfuscated = false
    }

    fun segment(text: String) = TitleManagerLegacyTextSegment(
        text = text,
        color = color,
        bold = bold,
        italic = italic,
        underlined = underlined,
        strikethrough = strikethrough,
        obfuscated = obfuscated
    )
}

private val typedLineBreakMarkers = arrayOf("%nl%", "<nl>", "{nl}", "\\n", "\n")

private fun String.splitTypedLineBreak(limit: Int = 0): List<String> {
    require(limit >= 0) { "Limit must be non-negative, but was $limit" }

    val result = mutableListOf<String>()
    var cursor = 0

    while (cursor <= length) {
        if (limit > 0 && result.size == limit - 1) {
            result += substring(cursor)
            return result
        }

        val next = typedLineBreakMarkers
            .asSequence()
            .mapNotNull { marker ->
                val index = indexOf(marker, cursor)
                if (index >= 0) index to marker.length else null
            }
            .minByOrNull { it.first }

        if (next == null) {
            result += substring(cursor)
            break
        }

        result += substring(cursor, next.first)
        cursor = next.first + next.second
    }

    if (limit == 0) {
        while (result.lastOrNull() == "") {
            result.removeAt(result.lastIndex)
        }
    }

    return result
}

private class ParsedAnimationText(
    val parsedLines: Array<IntermediaryParsedAnimationLine>,
    val lines: Array<TitleManagerParsedLine>,
    val errors: Array<TitleManagerParseError>
)

private fun buildVariablePlaceholderRegistry(
    parsedLines: Array<IntermediaryParsedAnimationLine>
): VariablePlaceholderRegistry<Unit> {
    val variableIds = parsedLines
        .flatMap { line -> line.parse().filterIsInstance<IntermediaryVariablePlaceholderNode>() }
        .map { it.id }
        .distinctBy { it.lowercase() }

    return VariablePlaceholderRegistry.build {
        for (id in variableIds) {
            val placeholderId = id
            addSimple(placeholderId) { data ->
                if (data == null) "%{$placeholderId}" else "%{$placeholderId:$data}"
            }
        }
    }
}

private fun buildAnimationPlaceholderRegistry(): AnimationPlaceholderRegistry<Unit> =
    AnimationPlaceholderRegistry.build {
        addCoreAnimationPlaceholders()
    }

private fun String.animationLines(): List<String> {
    if (isEmpty()) {
        return emptyList()
    }

    val normalizedText = replace("\r\n", "\n").replace('\r', '\n')
    val lines = normalizedText.split('\n')

    return if (normalizedText.endsWith('\n')) lines.dropLast(1) else lines
}
