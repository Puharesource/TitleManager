package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.bukkit.integration.ExternalRefresh
import dev.tarkan.titlemanager.bukkit.plugin.CustomTransformations
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Locale

private val formatName = Regex("[A-Za-z0-9_-]+")
private val decimalPattern = Regex("""[#0]+(?:,[#0]+)*(?:\.[#0]{1,12})?""")

@Serializable
data class PlaceholderConfiguration(
    val locale: String = "en-US",
    val numberFormat: NumberFormatConfiguration = NumberFormatConfiguration(),
    val dateFormat: String = "EEE, dd MMM yyyy HH:mm:ss z",
    val aliases: Map<String, String> = mapOf(),
    val formats: Map<String, NamedNumberFormatConfiguration> = emptyMap(),
    val refreshIntervalsMilliseconds: Map<String, Long> = emptyMap(),
) {
    init {
        for ((key, interval) in refreshIntervalsMilliseconds) {
            require(ExternalRefresh.token.matches(key)) {
                "Expected a PlaceholderAPI token, %{balance} or %{group} in refreshIntervalsMilliseconds, got '$key'"
            }
            require(interval in 100..86_400_000) {
                "Refresh interval for '$key' must be between 100 and 86400000 milliseconds"
            }
        }
    }

    @Transient
    internal var sourceFile = ConfigurationFiles.PLACEHOLDER_CONFIGURATION_FILE_NAME

    @Transient
    internal var transformations: CustomTransformations? = null

    @Transient
    val simpleDateFormat = SimpleDateFormat(dateFormat, Locale.forLanguageTag(locale))

    @Transient
    private val numberFormats = buildMap {
        for ((name, definition) in formats) {
            require(formatName.matches(name)) { "formats.$name: use letters A-Z, digits, '-' or '_' for the name." }
            val key = name.lowercase()
            require(key !in this) { "formats.$name: duplicate name. Names ignore case." }
            try {
                require(decimalPattern.matches(definition.pattern)) {
                    "Use a decimal pattern like '#,##0.00' with up to 12 decimal places."
                }
                put(key, NamedNumberFormat(definition, Locale.forLanguageTag(locale)))
            } catch (failure: IllegalArgumentException) {
                throw IllegalArgumentException("formats.$name.pattern: ${failure.message}", failure)
            }
        }
    }

    internal fun namedFormat(name: String): NamedNumberFormat {
        require(formatName.matches(name)) { "Use a format name with letters A-Z, digits, '-' or '_'." }
        return requireNotNull(numberFormats[name.lowercase()]) {
            "Unknown number format '$name'. Define formats.$name in $sourceFile."
        }
    }
}

@SerialName("NumberFormatConfiguration")
@Serializable
data class NumberFormatConfiguration(
    val enabled: Boolean = true,
    val format: String = "#,###.##",
) {
    init {
        DecimalFormat(format, DecimalFormatSymbols(Locale.ROOT))
    }
}

@Serializable
data class NamedNumberFormatConfiguration(
    val pattern: String,
    val prefix: String = "",
    val suffix: String = "",
)

internal class NamedNumberFormat(private val definition: NamedNumberFormatConfiguration, locale: Locale) {
    private val formatter = DecimalFormat(definition.pattern, DecimalFormatSymbols(locale))
    private val precision = formatter.maximumFractionDigits
    private val required = formatter.minimumFractionDigits

    fun round(number: BigDecimal): BigDecimal {
        val rounded = number.setScale(precision, RoundingMode.HALF_UP).stripTrailingZeros()
        return if (rounded.scale() < required) rounded.setScale(required) else rounded
    }

    fun display(number: BigDecimal): String = definition.prefix + synchronized(formatter) { formatter.format(number) } + definition.suffix
}
