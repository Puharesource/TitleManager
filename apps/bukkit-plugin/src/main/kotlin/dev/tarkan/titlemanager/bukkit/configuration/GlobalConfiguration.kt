package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.minecraft.authoring.SourceValue
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Locale

@Serializable
internal enum class InstalledMode {
    @SerialName("standard")
    STANDARD,

    @SerialName("api-only")
    API_ONLY,
}

@Serializable
internal enum class ReleaseTrack {
    @SerialName("stable")
    STABLE,

    @SerialName("beta")
    BETA,

    @SerialName("alpha")
    ALPHA,

    @SerialName("snapshot")
    SNAPSHOT,
}

@Serializable
internal class GlobalConfiguration(
    val schemaVersion: Int,
    val configVersion: Int = 0,
    val mode: InstalledMode = InstalledMode.STANDARD,
    val general: GeneralSettings = GeneralSettings(),
    val formatting: FormattingSettings = FormattingSettings(),
    val integrations: IntegrationSettings = IntegrationSettings(),
)

@Serializable
internal class GeneralSettings(
    val debug: Boolean = false,
    val checkForUpdates: Boolean = false,
    val updateTrack: ReleaseTrack = ReleaseTrack.STABLE,
)

@Serializable
internal class FormattingSettings(
    val textFormat: TextFormat = TextFormat.MINIMESSAGE,
    val locale: String = "en-US",
    val dateFormat: String = "EEE, dd MMM yyyy HH:mm:ss z",
    val numberFormat: NumberFormatConfiguration = NumberFormatConfiguration(),
    val fontFallbacks: Map<String, FontFallback> = emptyMap(),
)

@Serializable
internal class IntegrationSettings(val bungeeCord: Boolean = false)

@Serializable
internal class ReusablePlaceholders(
    val aliases: Map<String, String> = emptyMap(),
    val formats: Map<String, NamedNumberFormatConfiguration> = emptyMap(),
    val refreshIntervalsMilliseconds: Map<String, Long> = emptyMap(),
    val refreshIntervals: Map<String, String> = emptyMap(),
) {
    fun resolve(formatting: FormattingSettings) = PlaceholderConfiguration(
        formatting.locale,
        formatting.numberFormat,
        formatting.dateFormat,
        aliases,
        formats,
        refreshIntervalsMilliseconds,
        refreshIntervals,
    )
}

/** Compare explicitly supplied values before applying defaults from either layout. */
internal class GlobalSettings(private val root: SourceValue.Mapping) {
    val config = root.decodeSettings<GlobalConfiguration>()
    val defaults = advanced(null)

    init {
        if (config.schemaVersion != GLOBAL_SCHEMA_VERSION) root.entries.getValue("schemaVersion").fail("Use schemaVersion: $GLOBAL_SCHEMA_VERSION")
        val date = root.entries["formatting"]?.mapping()?.get("dateFormat")
        if (date != null) {
            try {
                SimpleDateFormat(config.formatting.dateFormat, Locale.forLanguageTag(config.formatting.locale))
            } catch (failure: IllegalArgumentException) {
                date.fail(failure.message.orEmpty())
            }
        }
    }

    fun advanced(split: SourceValue.Mapping?): AdvancedConfiguration {
        val old = split?.decodeSettings<AdvancedConfiguration>() ?: AdvancedConfiguration()
        return old.copy(
            configVersion = choose("configVersion", config.configVersion, split, old.configVersion),
            debug = choose("general.debug", config.general.debug, split, old.debug),
            usingConfig = choose("mode", config.mode == InstalledMode.STANDARD, split, old.usingConfig, "usingConfig"),
            usingBungeeCord = choose("integrations.bungeeCord", config.integrations.bungeeCord, split, old.usingBungeeCord, "usingBungeeCord"),
            checkForUpdates = choose("general.checkForUpdates", config.general.checkForUpdates, split, old.checkForUpdates),
            textFormat = choose("formatting.textFormat", config.formatting.textFormat, split, old.textFormat),
            fontFallbacks = choose("formatting.fontFallbacks", config.formatting.fontFallbacks, split, old.fontFallbacks),
        )
    }

    fun placeholders(split: SourceValue.Mapping): PlaceholderConfiguration {
        val old = split.decodeSettings<PlaceholderConfiguration>()
        return old.copy(
            locale = choose("formatting.locale", config.formatting.locale, split, old.locale),
            numberFormat = choose("formatting.numberFormat", config.formatting.numberFormat, split, old.numberFormat),
            dateFormat = choose("formatting.dateFormat", config.formatting.dateFormat, split, old.dateFormat),
        )
    }

    private fun <T> choose(path: String, current: T, split: SourceValue.Mapping?, old: T, key: String = path.substringAfterLast('.')): T {
        if (split == null || key !in split.entries) return current
        val group = if ('.' in path) root.entries[path.substringBefore('.')] else root
        val supplied = group?.mapping()?.get(path.substringAfterLast('.')) ?: return old
        if (old != current) {
            supplied.fail(
                "settings.conflict",
                "config.yml: $path conflicts with ${split.location.name}: $key. Keep the setting in one file.",
                null,
            )
        }
        return current
    }
}
