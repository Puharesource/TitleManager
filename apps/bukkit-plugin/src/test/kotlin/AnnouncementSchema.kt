package dev.tarkan.titlemanager.bukkit.configuration

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class AnnouncerFile(
    val textFormat: TextFormat? = null,
    val enabled: Boolean = false,
    val announcements: Map<String, AnnouncerEntryConfiguration> = emptyMap(),
    val messages: Map<String, AnnouncementMessage> = emptyMap(),
    val schedules: Map<String, AnnouncementSchedule> = emptyMap(),
)

@Serializable
data class AnnouncerEntryConfiguration(
    @TimeUnit("seconds") val interval: Long = 60,
    val timings: AnnouncerTimingConfiguration = AnnouncerTimingConfiguration(),
    val titles: List<String> = emptyList(),
    val actionbar: List<String> = emptyList(),
) {
    init {
        require(interval > 0) { "Announcer interval must be greater than zero seconds" }
    }
}

@Serializable
data class AnnouncerTimingConfiguration(
    @TimeUnit("ticks") val fadeIn: Int = 20,
    @TimeUnit("ticks") val stay: Int = 40,
    @TimeUnit("ticks") val fadeOut: Int = 20,
) {
    init {
        require(fadeIn >= 0) { "Announcer fade-in must not be negative" }
        require(stay >= 0) { "Announcer stay must not be negative" }
        require(fadeOut >= 0) { "Announcer fade-out must not be negative" }
    }
}

@Serializable
open class AnnouncementMessage(val chat: List<JsonElement>? = null) : MessageFields()

@Serializable
internal open class EntryFields(val reference: String? = null, val id: String? = null) : AnnouncementMessage()

@Serializable
internal class ScheduleEntryFields(val weight: Double = 1.0) : EntryFields()

@Serializable
class AnnouncementSchedule(
    val enabled: Boolean = true,
    @TimeUnit("ticks or elapsed") val interval: String,
    @TimeUnit("ticks or elapsed") val initialDelay: String? = null,
    val selection: String = "sequential",
    val avoidRepeats: Boolean = false,
    val persistSelection: Boolean = false,
    val defaults: MessageFields = MessageFields(),
    val messages: List<JsonElement>,
)
