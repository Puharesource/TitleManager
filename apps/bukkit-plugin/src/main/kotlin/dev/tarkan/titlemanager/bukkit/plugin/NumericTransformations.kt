package dev.tarkan.titlemanager.bukkit.plugin

import dev.tarkan.titlemanager.bukkit.configuration.PlaceholderConfiguration
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

private fun PlaceholderValue.numeric(): BigDecimal {
    number?.let { return it }
    // A player's name can look like an exponent. Only expand plain decimal text.
    require(!display.contains('e', ignoreCase = true))
    return display.toBigDecimal()
}

internal val numericArity = mapOf(
    "format" to 1, "number" to 0, "compact" to 0, "round" to 1, "fixed" to 1, "floor" to 0, "ceil" to 0, "pad" to 1, "percent" to 0,
    "add" to 1, "subtract" to 1, "multiply" to 1, "divide" to 1, "min" to 1, "max" to 1, "clamp" to 2
)

internal fun PlaceholderConfiguration.numericOperation(name: String, parts: List<String>): Transformation {
    return when (name) {
        "format" -> {
            val format = namedFormat(parts[1])
            Transformation(name) { value ->
                val rounded = format.round(value.numeric())
                PlaceholderValue(format.display(rounded), rounded, formattedNumber = true)
            }
        }
        "number" -> Transformation(name) { value ->
            val number = value.forDisplay()
            val format = NumberFormat.getNumberInstance(Locale.US).apply {
                minimumFractionDigits = number.scale().coerceAtLeast(0)
            }
            PlaceholderValue(format.format(number), number, formattedNumber = true)
        }
        "compact" -> Transformation(name) { value -> compact(value.numeric()) }
        "percent" -> Transformation(name) { value ->
            val number = value.forDisplay()
            val display = if (value.formattedNumber) value.display else number.toPlainString()
            PlaceholderValue("$display%", number, formattedNumber = true)
        }
        "pad" -> {
            val width = parts[1].toIntOrNull()
            require(width != null && width in 0..32767) { "'pad' expects an integer width from 0 to 32767." }
            Transformation(name) { value ->
                val number = value.forDisplay()
                val digits = number.abs().toPlainString()
                val sign = if (number.signum() < 0) "-" else ""
                val zeros = (width - digits.substringBefore('.').length).coerceAtLeast(0)
                PlaceholderValue(sign + "0".repeat(zeros) + digits, number, formattedNumber = true)
            }
        }
        "round", "fixed" -> {
            val precision = parts[1].toIntOrNull()
            require(precision != null && precision in 0..12) { "'$name' expects a precision from 0 to 12, got '${parts[1]}'." }
            rounding(name, precision, RoundingMode.HALF_UP)
        }
        "floor" -> rounding(name, 0, RoundingMode.FLOOR)
        "ceil" -> rounding(name, 0, RoundingMode.CEILING)
        else -> arithmetic(name, parts)
    }
}

private fun arithmetic(name: String, parts: List<String>): Transformation {
    fun decimal(argument: String): BigDecimal {
        val number = argument.takeUnless { it.contains('e', ignoreCase = true) }?.toBigDecimalOrNull()
        return requireNotNull(number) { "'$name' expects a decimal number, got '$argument'." }
    }
    val operand = decimal(parts[1])
    val upper = parts.getOrNull(2)?.let(::decimal)
    require(name != "divide" || operand.signum() != 0) { "'divide' expects a nonzero divisor." }
    require(upper == null || operand <= upper) { "'clamp' expects the minimum first, then an equal or greater maximum." }
    return Transformation(name) { value ->
        val number = value.numeric()
        val result = when (name) {
            "add" -> number + operand
            "subtract" -> number - operand
            "multiply" -> number * operand
            "divide" -> number.divide(operand, MathContext.DECIMAL128)
            "min" -> number.min(operand)
            "max" -> number.max(operand)
            "clamp" -> number.coerceIn(operand, upper)
            else -> error("Missing transformation '$name'")
        }
        PlaceholderValue(result.defaultDisplay().toPlainString(), result)
    }
}

private fun rounding(name: String, precision: Int, mode: RoundingMode) = Transformation(name) { value ->
    val rounded = value.numeric().setScale(precision, mode)
    val number = if (name == "fixed") rounded else rounded.stripTrailingZeros()
    PlaceholderValue(number.toPlainString(), number, formattedNumber = true)
}

private fun PlaceholderValue.forDisplay(): BigDecimal =
    if (formattedNumber) numeric() else numeric().defaultDisplay()

private fun BigDecimal.defaultDisplay() = setScale(2, RoundingMode.HALF_UP).stripTrailingZeros()

private val suffixes = listOf("", "K", "M", "B", "T")
private val thousand = BigDecimal(1000)

private fun compact(number: BigDecimal): PlaceholderValue {
    var unit = 0
    var amount = number.setScale(2, RoundingMode.HALF_UP)
    while (amount.abs() >= thousand && unit < suffixes.lastIndex) {
        unit++
        amount = number.movePointLeft(unit * 3).setScale(2, RoundingMode.HALF_UP)
    }
    val text = amount.stripTrailingZeros().toPlainString() + suffixes[unit]
    return PlaceholderValue(text, amount.movePointRight(unit * 3).stripTrailingZeros(), formattedNumber = true)
}
