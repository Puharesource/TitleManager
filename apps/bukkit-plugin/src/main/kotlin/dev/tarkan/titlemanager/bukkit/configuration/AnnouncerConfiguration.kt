package dev.tarkan.titlemanager.bukkit.configuration

import com.charleskorn.kaml.YamlMap
import com.charleskorn.kaml.YamlNode
import com.charleskorn.kaml.YamlScalar
import dev.tarkan.titlemanager.selection.SelectionStrategy
import dev.tarkan.titlemanager.time.TitleManagerDuration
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
open class AnnouncementMessage(val chat: List<String>? = null) : MessageFields()

@Serializable
private class EntryFields(val reference: String? = null, val id: String? = null) : AnnouncementMessage()

@Serializable
class AnnouncementSchedule(
    val enabled: Boolean = true,
    @TimeUnit("ticks or elapsed") val interval: String,
    @TimeUnit("ticks or elapsed") val initialDelay: String? = null,
    val selection: String = "sequential",
    val avoidRepeats: Boolean = false,
    val defaults: MessageFields = MessageFields(),
    val messages: List<YamlNode>
)

internal class AnnouncementEntry(
    val id: String?,
    val message: DisplayMessage,
    val chat: List<String>,
    path: String,
    fields: AnnouncementMessage
) {
    init {
        require(!message.title.isNullOrBlank() || !message.subtitle.isNullOrBlank() ||
            message.actionbar != null || message.bossBar != null || chat.any(String::isNotBlank)) {
            "$path needs a Title, subtitle, Actionbar, Boss bar or chat"
        }
    }

    val text = fields.configuredText(path, message)
}

// Diagnose text at the source, even if a definition is referenced by many schedules.
internal fun MessageFields.configuredText(path: String, message: DisplayMessage) = buildList {
    val file = when {
        path.startsWith("welcome") -> ConfigurationFiles.WELCOME_CONFIGURATION_FILE_NAME
        path.startsWith("countdowns.") -> ConfigurationFiles.COUNTDOWNS_CONFIGURATION_FILE_NAME
        else -> ConfigurationFiles.ANNOUNCER_CONFIGURATION_FILE_NAME
    }
    fun addText(key: String, value: String?) {
        if (value != null) add(ConfiguredText(file, "$path.$key", value))
    }
    addText("title", title)
    addText("subtitle", subtitle)
    if (actionbar != null && message.actionbar?.reference == null) addText("actionbar.text", message.actionbar?.text)
    if (bossBar is YamlMap) {
        for ((key, source) in message.bossBar?.displays?.base?.sources.orEmpty()) {
            if (bossBar.get<YamlNode>(key.substringBefore('.')) != null) addText("bossBar.$key", source)
        }
    }
    if (this@configuredText is AnnouncementMessage) chat?.forEachIndexed { index, line -> addText("chat[$index]", line) }
}

internal class ResolvedSchedule(
    val enabled: Boolean,
    val interval: TitleManagerDuration,
    val initialDelay: TitleManagerDuration,
    val selection: SelectionStrategy,
    val avoidRepeats: Boolean,
    val defaultText: List<ConfiguredText>,
    val defaultBossBar: MessageBossBar?,
    val messages: List<AnnouncementEntry>
)

/** Load definitions and previewable entries independently of automatic scheduling. */
internal class AnnouncementCatalog(
    private val file: AnnouncerConfiguration,
    private val bars: BossBarsConfiguration,
    private val actionbars: ActionbarConfiguration
) {
    val messages = file.messages.mapValues { (id, fields) ->
        val path = "messages.$id"
        requireId(id, path)
        AnnouncementEntry(id, fields.resolve(path, bars, actionbars), fields.chat.orEmpty(), path, fields)
    }

    val schedules = file.schedules.mapValues { (id, schedule) ->
        val path = "schedules.$id"
        requireId(id, path)
        val defaults = schedule.defaults.resolve("$path.defaults", bars, actionbars)
        val interval = schedule.interval.durationAt("$path.interval", positive = true)
        val strategy = requireNotNull(SelectionStrategy.entries.find { it.name.equals(schedule.selection, ignoreCase = true) }) {
            "$path.selection has unknown strategy '${schedule.selection}'"
        }
        ResolvedSchedule(
            schedule.enabled,
            interval,
            schedule.initialDelay?.durationAt("$path.initialDelay") ?: interval,
            strategy,
            schedule.avoidRepeats,
            schedule.defaults.configuredText("$path.defaults", defaults),
            defaults.bossBar,
            schedule.messages.mapIndexed { index, node -> resolve(node, "$path.messages[$index]", defaults) }
        )
    }

    fun resolve(node: YamlNode, path: String, defaults: DisplayMessage = DisplayMessage()): AnnouncementEntry {
        val fields = if (node is YamlScalar) EntryFields(node.content)
            else node.decodeAt<EntryFields>(path)
        fields.id?.let { requireId(it, "$path.id") }
        val source = fields.reference?.let { name ->
            requireNotNull(file.messages[name]) { "$path.reference: unknown Announcement '$name'" }
        }
        val base = source?.resolve("messages.${fields.reference}", bars, actionbars, defaults) ?: defaults
        val message = fields.resolve(path, bars, actionbars, base)
        return AnnouncementEntry(fields.id ?: fields.reference, message, fields.chat ?: source?.chat.orEmpty(), path, fields)
    }

    private fun requireId(id: String, path: String) {
        require(id.isNotBlank() && id.none(Char::isWhitespace) && !id.startsWith('#') && !id.startsWith('-')) {
            "$path needs a name without spaces or a leading '#' or '-'"
        }
    }
}
