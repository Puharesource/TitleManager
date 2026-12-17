package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.text.RichStyle
import java.util.UUID
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class TextFormat {
    @SerialName("legacy") LEGACY,
    @SerialName("minimessage") MINIMESSAGE,
    @SerialName("mixed") MIXED
}

@Serializable
data class AdvancedConfiguration(
    val configVersion: Int = 0,
    val threadPoolSize: Int = 4,
    val debug: Boolean = false,
    val usingConfig: Boolean = true,
    val usingBungeeCord: Boolean = false,
    val checkForUpdates: Boolean = false,
    val preventDuplicatePackets: Boolean = true,
    val databaseConnectionString: String = "",
    val textFormat: TextFormat = TextFormat.LEGACY,
    val fontFallbacks: Map<String, FontFallback> = emptyMap()
) {
    init {
        for ((key, fallback) in fontFallbacks) {
            val path = "fontFallbacks.$key"
            try {
                RichStyle(font = key)
            } catch (error: IllegalArgumentException) {
                throw IllegalArgumentException("$path: ${error.message}", error)
            }
            fallback.validate(path)
        }
    }
}

@Serializable
data class FontFallback(
    val font: String = "minecraft:default",
    val text: String? = null,
    val packId: String? = null
) {
    internal fun validate(path: String) {
        require(font == "minecraft:default") { "$path.font must be minecraft:default." }
        require(text == null || text.isNotBlank() && !unreadable.containsMatchIn(text)) {
            "$path.text must be readable literal text without control codes or private-use glyphs."
        }
        require(packId == null || runCatching { UUID.fromString(packId).toString() }.getOrNull() == packId) {
            "$path.packId must be a lowercase pack UUID."
        }
    }

    companion object {
        private val unreadable = Regex("""[§\p{Cc}\p{Co}]""")
    }
}
