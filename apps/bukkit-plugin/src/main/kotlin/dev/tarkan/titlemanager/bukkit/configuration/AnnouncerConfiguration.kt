package dev.tarkan.titlemanager.bukkit.configuration

import com.charleskorn.kaml.YamlMap
import com.charleskorn.kaml.YamlNode
import com.charleskorn.kaml.YamlScalar
import dev.tarkan.titlemanager.bukkit.api.Announcement
import dev.tarkan.titlemanager.selection.SelectionStrategy
import dev.tarkan.titlemanager.selection.SelectionWarning
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.net.URI
import java.net.URISyntaxException

@Serializable
data class AnnouncerConfiguration(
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
open class AnnouncementMessage(val chat: List<YamlNode>? = null) : MessageFields() {
    internal fun chatLines(path: String) = chat?.mapIndexed { index, node ->
        if (node is YamlScalar) {
            AnnouncementChatLine(node.content)
        } else {
            node.decodeAt<AnnouncementChatLine>("$path.chat[$index]")
        }
    }
}

@Serializable
internal class AnnouncementChatLine(val text: String, val hover: String? = null, val click: ChatClick? = null)

@Serializable
internal class ChatClick(val action: Action, val value: String) {
    init {
        require(value.isNotBlank()) { "click.value must not be blank" }
        if (action == Action.OPEN_URL && '%' !in value && "\${" !in value) {
            require(isWebLink(value)) { "click.value requires an http or https URL" }
        }
    }

    companion object {
        fun isWebLink(value: String): Boolean = try {
            val url = URI(value)
            url.host != null && (url.scheme.equals("http", true) || url.scheme.equals("https", true))
        } catch (_: URISyntaxException) {
            false
        }
    }

    @Serializable
    enum class Action {
        @SerialName("open_url")
        OPEN_URL,

        @SerialName("suggest_command")
        SUGGEST_COMMAND,

        @SerialName("copy_to_clipboard")
        COPY_TO_CLIPBOARD,
    }
}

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
    val messages: List<YamlNode>,
)

internal class AnnouncementEntry(
    val id: String?,
    val message: DisplayMessage,
    val chat: List<AnnouncementChatLine>,
    path: String,
    fields: AnnouncementMessage? = null,
    rotationSlot: Boolean = false,
    val weight: Double = 1.0,
) {
    init {
        // Blank Title slots consume their position without replacing the current Title.
        require(
            (rotationSlot && (fields?.title != null || fields?.subtitle != null)) ||
                !message.title.isNullOrBlank() || !message.subtitle.isNullOrBlank() ||
                message.actionbar != null || message.bossBar != null || chat.any { it.text.isNotBlank() },
        ) {
            "$path needs a Title, subtitle, Actionbar, Boss bar or chat"
        }
    }

    val explicitId = (fields as? EntryFields)?.id
    val reference = (fields as? EntryFields)?.reference
    val text = fields?.configuredText(path, message, if (fields.chat != null) chat else emptyList()).orEmpty()
}

// Diagnose text at the source, even if a definition is referenced by many schedules.
internal fun MessageFields.configuredText(
    path: String,
    message: DisplayMessage,
    chat: List<AnnouncementChatLine> = emptyList(),
) = buildList {
    val file = when {
        path.startsWith("welcome") -> ConfigurationFiles.WELCOME_CONFIGURATION_FILE_NAME
        path.startsWith("countdowns.") -> ConfigurationFiles.COUNTDOWNS_CONFIGURATION_FILE_NAME
        else -> ConfigurationFiles.ANNOUNCER_CONFIGURATION_FILE_NAME
    }
    fun addText(key: String, value: String?, usage: ConfiguredText.Usage = ConfiguredText.Usage.DISPLAY) {
        if (value != null) add(ConfiguredText(file, "$path.$key", value, usage))
    }
    addText("title", title)
    addText("subtitle", subtitle)
    if (actionbar != null && message.actionbar?.reference == null) addText("actionbar.text", message.actionbar?.text)
    if (bossBar is YamlMap) {
        for ((key, source) in message.bossBar?.displays?.base?.sources.orEmpty()) {
            if (bossBar.get<YamlNode>(key.substringBefore('.')) != null) addText("bossBar.$key", source)
        }
    }
    chat.forEachIndexed { index, line ->
        addText("chat[$index].text", line.text, ConfiguredText.Usage.CHAT)
        addText("chat[$index].hover", line.hover, ConfiguredText.Usage.CHAT)
        addText("chat[$index].click.value", line.click?.value, ConfiguredText.Usage.CLICK_VALUE)
    }
}

internal class ResolvedSchedule(
    val enabled: Boolean,
    val interval: TitleManagerDuration,
    val initialDelay: TitleManagerDuration,
    val selection: SelectionStrategy,
    val avoidRepeats: Boolean,
    val persistSelection: Boolean,
    val defaultText: List<ConfiguredText>,
    val defaultBossBar: MessageBossBar?,
    val messages: List<AnnouncementEntry>,
)

/** Load definitions and previewable entries independently of automatic scheduling. */
internal class AnnouncementCatalog(
    private val file: AnnouncerConfiguration,
    private val bars: BossBarsConfiguration,
    private val actionbars: ActionbarConfiguration,
    private val fileName: String,
) {
    val messages = file.messages.mapValues { (id, fields) ->
        val path = "messages.$id"
        requireId(id, path)
        AnnouncementEntry(id, fields.resolve(path, bars, actionbars), fields.chatLines(path).orEmpty(), path, fields)
    }

    val schedules = file.schedules.mapValues { (id, schedule) ->
        val path = "schedules.$id"
        requireId(id, path)
        val defaults = schedule.defaults.resolve("$path.defaults", bars, actionbars)
        val interval = schedule.interval.durationAt("$path.interval", positive = true)
        val strategy = requireNotNull(SelectionStrategy.entries.find { it.name.equals(schedule.selection, ignoreCase = true) }) {
            "$path.selection has unknown strategy '${schedule.selection}'"
        }
        val initialDelay = schedule.initialDelay?.durationAt("$path.initialDelay") ?: interval
        val entries = schedule.messages.mapIndexed { index, node ->
            resolve(node, "$path.messages[$index]", defaults, rotationSlot = true)
        }
        val references = if (schedule.persistSelection) entries.groupingBy { it.reference }.eachCount() else emptyMap()
        val positions = mutableMapOf<String, Int>()
        entries.forEachIndexed { index, entry ->
            if (entry.reference != null && references.getOrDefault(entry.reference, 0) > 1) {
                require(entry.explicitId != null) {
                    "$path.messages[$index] repeats '${entry.reference}'. With persistSelection: true, " +
                        "give every reference to '${entry.reference}' a unique id."
                }
            }
            val name = entry.id ?: return@forEachIndexed
            val previous = positions.putIfAbsent(name, index) ?: return@forEachIndexed
            require(entry.explicitId == null && entries[previous].explicitId == null) {
                "$path.messages[$index] duplicates '$name' from messages[$previous]. Give each entry a unique id."
            }
        }
        ResolvedSchedule(
            schedule.enabled,
            interval,
            initialDelay,
            strategy,
            schedule.avoidRepeats,
            schedule.persistSelection,
            schedule.defaults.configuredText("$path.defaults", defaults),
            defaults.bossBar,
            entries,
        )
    }

    val warnings = buildList {
        for ((id, schedule) in schedules) {
            val entries = schedule.messages
            if (schedule.persistSelection) {
                val index = entries.indexOfFirst { it.id == null }
                if (index >= 0) {
                    add(
                        "$fileName: schedules.$id.messages[$index] has no id. " +
                            "Give each inline entry a unique id before reordering to preserve saved selection history.",
                    )
                }
            }
            if (schedule.selection == SelectionStrategy.WEIGHTED && schedule.avoidRepeats &&
                entries.size == 2 && entries[0].weight != entries[1].weight
            ) {
                add(
                    "$fileName: schedules.$id: ${SelectionWarning.INEFFECTIVE_WEIGHTS.message} " +
                        "Set avoidRepeats: false for proportional selection.",
                )
            }
        }
    }

    fun resolve(input: Announcement): AnnouncementEntry {
        val source = input.reference?.let { requireNotNull(messages[it]) { "Unknown Announcement '$it'" } }
        val base = source?.message ?: DisplayMessage()
        val action = input.actionbar?.let {
            val definition = ActionbarMessageConfiguration(it)
            definition.validate("Announcement.actionbar")
            MessageActionbar(definition, input.actionbarDelay ?: base.actionbar?.delay, null, null)
        } ?: base.actionbar?.let { MessageActionbar(it.definition, input.actionbarDelay ?: it.delay, it.reference, it.namedFormat) }
        val boss = input.bossBar?.let {
            BarFields(reference = it).resolve("Announcement.bossBar", bars, base.bossBar)
        } ?: base.bossBar
        val message = DisplayMessage(
            input.title ?: base.title,
            input.subtitle ?: base.subtitle,
            base.timings,
            input.delay ?: base.delay,
            action,
            boss?.let { MessageBossBar(it.id, it.definition, it.displays, input.bossBarDelay ?: it.delay, it.reference, it.localText) },
        )
        return AnnouncementEntry(input.reference, message, input.chat?.map(::AnnouncementChatLine) ?: source?.chat.orEmpty(), "Announcement")
    }

    fun resolve(node: YamlNode, path: String, defaults: DisplayMessage = DisplayMessage(), rotationSlot: Boolean = false): AnnouncementEntry {
        val fields = when {
            node is YamlScalar -> EntryFields(node.content)
            rotationSlot -> node.decodeAt<ScheduleEntryFields>(path)
            else -> node.decodeAt<EntryFields>(path)
        }
        fields.id?.let { requireId(it, "$path.id") }
        val weight = (fields as? ScheduleEntryFields)?.weight ?: 1.0
        require(weight.isFinite() && weight > 0) { "$path.weight must be positive and finite" }
        val source = fields.reference?.let { name ->
            requireNotNull(file.messages[name]) { "$path.reference: unknown Announcement '$name'" }
        }
        val base = source?.resolve("messages.${fields.reference}", bars, actionbars, defaults) ?: defaults
        val message = fields.resolve(path, bars, actionbars, base, rotationSlot)
        return AnnouncementEntry(
            fields.id ?: fields.reference,
            message,
            fields.chatLines(path) ?: messages[fields.reference]?.chat.orEmpty(),
            path,
            fields,
            rotationSlot,
            weight,
        )
    }

    private fun requireId(id: String, path: String) {
        require(id.isNotBlank() && id.none(Char::isWhitespace) && !id.startsWith('#') && !id.startsWith('-')) {
            "$path needs a name without spaces or a leading '#' or '-'"
        }
    }
}
