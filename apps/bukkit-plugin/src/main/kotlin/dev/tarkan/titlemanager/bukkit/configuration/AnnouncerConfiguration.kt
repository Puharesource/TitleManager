package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.bukkit.api.Announcement
import dev.tarkan.titlemanager.minecraft.authoring.ResolvedAnnouncements
import dev.tarkan.titlemanager.minecraft.authoring.SourceValue
import dev.tarkan.titlemanager.selection.SelectionStrategy
import dev.tarkan.titlemanager.selection.SelectionWarning
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.net.URI
import java.net.URISyntaxException
import dev.tarkan.titlemanager.minecraft.authoring.AnnouncementEntry as DesignEntry

class AnnouncerConfiguration internal constructor(internal val design: ResolvedAnnouncements) {
    val enabled = design.enabled
    val textFormat = design.textFormat?.let { TextFormat.valueOf(it.name) }
    val announcements = design.announcements
    val schedules = design.schedules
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

internal class AnnouncementEntry(
    val id: String?,
    val message: DisplayMessage,
    val chat: List<AnnouncementChatLine>,
    val text: List<ConfiguredText> = emptyList(),
    val weight: Double = 1.0,
)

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

internal class AnnouncementCatalog(
    private val design: ResolvedAnnouncements,
    private val adapter: MessageAdapter,
    private val fileName: String,
) {
    val messages = design.messages.mapValues { entry(it.value) }
    val schedules = design.schedules.mapValues { (_, schedule) ->
        ResolvedSchedule(
            schedule.enabled,
            schedule.interval,
            schedule.initialDelay,
            SelectionStrategy.valueOf(schedule.selection.name),
            schedule.avoidRepeats,
            schedule.persistSelection,
            schedule.defaults.configuredText(),
            adapter.display(schedule.defaults).bossBar,
            schedule.messages.map(::entry),
        )
    }

    private fun entry(input: DesignEntry): AnnouncementEntry {
        val chat = input.chat.mapIndexed { index, line ->
            try {
                AnnouncementChatLine(line.text, line.hover, line.click?.let { ChatClick(ChatClick.Action.valueOf(it.action.name), it.value) })
            } catch (failure: IllegalArgumentException) {
                throw IllegalArgumentException("${input.message.path}.chat[$index]: ${failure.message}", failure)
            }
        }
        return AnnouncementEntry(input.id, adapter.display(input.message), chat, input.message.configuredText(), input.weight)
    }

    fun resolve(input: SourceValue) = entry(design.resolve(input))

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
        val action = resolveActionbar(input, base)
        val boss = input.bossBar?.let {
            adapter.namedBar(it, base.bossBar)
        } ?: base.bossBar
        val message = DisplayMessage(
            input.title ?: base.title,
            input.subtitle ?: base.subtitle,
            base.timings,
            input.delay ?: base.delay,
            action,
            boss?.let { MessageBossBar(it.id, it.definition, it.displays, input.bossBarDelay ?: it.delay, it.reference, it.localText) },
        )
        val chat = input.chat?.map(::AnnouncementChatLine) ?: source?.chat.orEmpty()
        requireContent(message, chat)
        return AnnouncementEntry(input.reference, message, chat)
    }

    private fun resolveActionbar(input: Announcement, base: DisplayMessage): MessageActionbar? = input.actionbar?.let {
        val definition = ActionbarMessageConfiguration(it)
        definition.validate("Announcement.actionbar")
        MessageActionbar(definition, input.actionbarDelay ?: base.actionbar?.delay, null, null)
    } ?: base.actionbar?.let { MessageActionbar(it.definition, input.actionbarDelay ?: it.delay, it.reference, it.namedFormat) }

    private fun requireContent(message: DisplayMessage, chat: List<AnnouncementChatLine>) {
        require(!message.title.isNullOrBlank() || !message.subtitle.isNullOrBlank() || message.actionbar != null || message.bossBar != null || chat.any { it.text.isNotBlank() }) {
            "Announcement needs a Title, subtitle, Actionbar, Boss bar or chat"
        }
    }
}
