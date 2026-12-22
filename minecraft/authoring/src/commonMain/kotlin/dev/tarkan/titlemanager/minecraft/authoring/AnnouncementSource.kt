package dev.tarkan.titlemanager.minecraft.authoring

import dev.tarkan.titlemanager.time.TitleManagerDuration

private val rootKeys = setOf("extensions", "enabled", "textFormat", "announcements", "messages", "schedules")
private val scheduleKeys = setOf("enabled", "interval", "initialDelay", "selection", "avoidRepeats", "persistSelection", "defaults", "messages")
private val definitionKeys = messageKeys + "chat"
private val entryKeys = definitionKeys + setOf("reference", "id")
private val rotationKeys = entryKeys + "weight"

class AnnouncementSource(val source: SourceValue) {
    fun resolve(library: MessageLibrary) = ResolvedAnnouncements(source.mapping(rootKeys), library)
}

class ResolvedAnnouncements internal constructor(fields: Map<String, SourceValue>, private val library: MessageLibrary) {
    val enabled = fields["enabled"]?.boolean() ?: false
    val textFormat = fields["textFormat"]?.optional()?.textMode()
    val announcements = fields["announcements"]?.mapping().orEmpty().mapValues { LegacyAnnouncement(it.value) }
    val messages = fields["messages"]?.mapping().orEmpty().mapValues { (id, value) ->
        value.requireId(id)
        val local = value.settings(definitionKeys)
        val message = library.resolve("messages.$id", local)
        AnnouncementEntry(id, null, null, 1.0, message, local["chat"]?.chat().orEmpty()).also { it.checkContent(value, false) }
    }

    val schedules = fields["schedules"]?.mapping().orEmpty().mapValues { (id, node) ->
        node.requireId(id)
        val settings = node.mapping(scheduleKeys)
        val defaults = library.resolve("schedules.$id.defaults", settings["defaults"]?.settings(messageKeys).orEmpty())
        val interval = settings["interval"]?.duration() ?: node.field("interval").fail("Schedule interval is required")
        val initialDelay = settings["initialDelay"]?.optional()?.duration(false) ?: interval
        val selection = settings["selection"]?.selection() ?: MessageSelection.SEQUENTIAL
        val persist = settings["persistSelection"]?.boolean() ?: false
        val slots = settings["messages"]?.sequence() ?: node.field("messages").fail("Schedule messages are required")
        val entries = slots.map { entry(it, defaults) }
        val references = if (persist) entries.groupingBy { it.reference }.eachCount() else emptyMap()
        val positions = mutableMapOf<String, Int>()
        entries.forEachIndexed { index, entry ->
            val name = entry.id ?: return@forEachIndexed
            if (entry.explicitId == null && (references[name] ?: 0) > 1) {
                slots[index].conflict("announcement.duplicate", "With persistSelection: true, give every reference to '$name' a unique id.")
            }
            val previous = positions[name]
            if (previous != null && (entry.explicitId != null || entries[previous].explicitId != null)) {
                slots[index].conflict("announcement.duplicate", "Duplicate '$name' from messages[$previous]. Give each entry a unique id.")
            }
            positions[name] = index
        }
        ResolvedSchedule(
            settings["enabled"]?.boolean() ?: true,
            interval,
            initialDelay,
            selection,
            settings["avoidRepeats"]?.boolean() ?: false,
            persist,
            defaults,
            entries,
        )
    }

    /** Resolve a Countdown milestone, completion or cancellation against the same manual definitions. */
    fun resolve(input: SourceValue): AnnouncementEntry = entry(input, null)

    private fun entry(input: SourceValue, defaults: ResolvedMessage?): AnnouncementEntry {
        val rotation = defaults != null
        val fields = when {
            input is SourceValue.Scalar -> mapOf("reference" to input)
            rotation -> input.mapping(rotationKeys)
            else -> input.mapping(entryKeys)
        }
        val weight = fields["weight"]?.weight() ?: 1.0
        val local = fields.filterValues { it !is SourceValue.Null }
        val id = local["id"]?.let { it.text().also(input::requireId) }
        val reference = local["reference"]?.text()
        val source = reference?.let {
            messages[it] ?: input.field("reference").conflict("announcement.missing", "Unknown Announcement '$it'")
        }
        val base = when {
            source == null -> defaults
            defaults == null -> source.message
            else -> library.resolve(source.message.path, source.message.fields, defaults)
        }
        val message = library.resolve(input.location.path, local, base, rotation = rotation)
        val chat = local["chat"]?.chat() ?: source?.chat.orEmpty()
        return AnnouncementEntry(id ?: reference, id, reference, weight, message, chat).also { it.checkContent(input, rotation) }
    }
}

private fun SourceValue.requireId(id: String) {
    if (id.isBlank() || id.any(Char::isWhitespace) || id.startsWith('#') || id.startsWith('-')) {
        fail("Use a name without spaces or a leading '#' or '-'")
    }
}

class ResolvedSchedule internal constructor(
    val enabled: Boolean,
    val interval: TitleManagerDuration,
    val initialDelay: TitleManagerDuration,
    val selection: MessageSelection,
    val avoidRepeats: Boolean,
    val persistSelection: Boolean,
    val defaults: ResolvedMessage,
    val messages: List<AnnouncementEntry>,
)

class AnnouncementEntry internal constructor(
    val id: String?,
    internal val explicitId: String?,
    internal val reference: String?,
    val weight: Double,
    val message: ResolvedMessage,
    val chat: List<AnnouncementChat>,
) {
    internal fun checkContent(input: SourceValue, rotation: Boolean) {
        // Blank Title slots consume their position without replacing the current Title.
        if (rotation && ("title" in message.fields || "subtitle" in message.fields)) return
        if (message.title.isNullOrBlank() && message.subtitle.isNullOrBlank() && message.actionbar == null &&
            message.bossBar == null && chat.none { it.text.isNotBlank() }
        ) {
            input.fail("Supply a Title, subtitle, Actionbar, Boss bar or chat")
        }
    }
}

class AnnouncementChat internal constructor(val text: String, val hover: String?, val click: ChatInteraction?)

class ChatInteraction internal constructor(val action: Action, val value: String) {
    enum class Action { OPEN_URL, SUGGEST_COMMAND, COPY_TO_CLIPBOARD }
}

private fun SourceValue.chat() = sequence().map { line ->
    if (line is SourceValue.Scalar) {
        AnnouncementChat(line.text(), null, null)
    } else {
        val fields = line.settings(setOf("text", "hover", "click"))
        val text = fields["text"]?.text() ?: line.field("text").fail("Chat text is required")
        AnnouncementChat(text, fields["hover"]?.text(), fields["click"]?.interaction())
    }
}

private fun SourceValue.interaction(): ChatInteraction {
    val fields = mapping(setOf("action", "value"))
    val name = fields["action"]?.text() ?: field("action").fail("Click action is required")
    val action = ChatInteraction.Action.entries.find { it.name.lowercase() == name } ?: field("action").fail("Unknown click action '$name'")
    val value = fields["value"]?.text() ?: field("value").fail("Click value is required")
    if (value.isBlank()) field("value").fail("Click value must not be blank")
    if (action == ChatInteraction.Action.OPEN_URL && '%' !in value && "\${" !in value &&
        !Regex("https?://[^/\\s?#]+[^\\s]*", RegexOption.IGNORE_CASE).matches(value)
    ) {
        field("value").fail("Use an http or https URL")
    }
    return ChatInteraction(action, value)
}

class LegacyAnnouncement internal constructor(input: SourceValue) {
    private val fields = input.mapping(setOf("interval", "timings", "titles", "actionbar"))
    val interval = fields["interval"]?.let {
        val seconds = it.long()
        if (seconds !in 1..Long.MAX_VALUE / 20) it.fail("Announcer interval must be greater than zero seconds and fit in ticks")
        seconds
    } ?: 60L
    val intervalTicks = interval * 20
    val timings = LegacyTimings(fields["timings"]?.mapping(setOf("fadeIn", "stay", "fadeOut")).orEmpty())
    val titles = fields["titles"]?.sequence().orEmpty().map { it.text() }
    val actionbar = fields["actionbar"]?.sequence().orEmpty().map { it.text() }
}

class LegacyTimings internal constructor(fields: Map<String, SourceValue>) {
    val fadeIn = fields["fadeIn"]?.legacyTicks("Announcer fade-in") ?: 20
    val stay = fields["stay"]?.legacyTicks("Announcer stay") ?: 40
    val fadeOut = fields["fadeOut"]?.legacyTicks("Announcer fade-out") ?: 20
}
