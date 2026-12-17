package dev.tarkan.titlemanager.bukkit.configuration

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlNode
import com.charleskorn.kaml.YamlScalar
import kotlinx.serialization.Serializable

@Serializable
data class AnnouncerConfiguration(
    val textFormat: TextFormat? = null,
    val enabled: Boolean = false,
    val announcements: Map<String, AnnouncerEntryConfiguration> = emptyMap(),
    val messages: Map<String, AnnouncementMessage> = emptyMap(),
    val schedules: Map<String, AnnouncementSchedule> = emptyMap()
)

@Serializable
data class AnnouncerEntryConfiguration(
    @TimeUnit("seconds") val interval: Long = 60,
    val timings: AnnouncerTimingConfiguration = AnnouncerTimingConfiguration(),
    val titles: List<String> = emptyList(),
    val actionbar: List<String> = emptyList()
) {
    init {
        require(interval > 0) { "Announcer interval must be greater than zero seconds" }
    }
}

@Serializable
data class AnnouncerTimingConfiguration(
    @TimeUnit("ticks") val fadeIn: Int = 20,
    @TimeUnit("ticks") val stay: Int = 40,
    @TimeUnit("ticks") val fadeOut: Int = 20
) {
    init {
        require(fadeIn >= 0) { "Announcer fade-in must not be negative" }
        require(stay >= 0) { "Announcer stay must not be negative" }
        require(fadeOut >= 0) { "Announcer fade-out must not be negative" }
    }
}

@Serializable
class AnnouncementMessage(val reference: String? = null) : MessageFields()

@Serializable
class AnnouncementSchedule(
    val enabled: Boolean = true,
    val interval: String,
    val defaults: MessageFields = MessageFields(),
    val messages: List<YamlNode>
)

internal class AnnouncementEntry(val reference: String?, val message: DisplayMessage)

internal class AnnouncementCatalog(private val file: AnnouncerConfiguration) {
    val messages = file.messages.mapValues { (id, fields) -> fields.resolve("messages.$id") }
    val schedules = file.schedules.mapValues { (id, schedule) ->
        val path = "schedules.$id"
        val defaults = schedule.defaults.resolve("$path.defaults")
        schedule.messages.mapIndexed { index, node ->
            val entry = if (node is YamlScalar) AnnouncementMessage(node.content)
                else Yaml.default.decodeFromYamlNode<AnnouncementMessage>(node)
            val setting = "$path.messages[$index]"
            val base = entry.reference?.let { name ->
                requireNotNull(file.messages[name]) { "$setting.reference: unknown Announcement '$name'" }
                    .resolve("messages.$name", defaults)
            } ?: defaults
            AnnouncementEntry(entry.reference, entry.resolve(setting, base))
        }
    }
}
