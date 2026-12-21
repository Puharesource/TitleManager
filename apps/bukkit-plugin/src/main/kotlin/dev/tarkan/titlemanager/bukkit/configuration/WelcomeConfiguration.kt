package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.minecraft.hud.welcome.Welcome
import dev.tarkan.titlemanager.selection.SelectionEntry
import dev.tarkan.titlemanager.selection.SelectionStrategy
import dev.tarkan.titlemanager.selection.SelectionWarning
import kotlinx.serialization.Serializable

@Serializable
internal open class WelcomeVariantFields(
    val enabled: Boolean? = null,
    val weight: Double? = null,
) : MessageFields()

@Serializable
internal open class WelcomeFields(
    val selection: String? = null,
    val avoidRepeats: Boolean? = null,
    val variants: Map<String, WelcomeVariantFields>? = null,
) : WelcomeVariantFields()

@Serializable
internal class WelcomeWorldFields(
    val onJoin: WelcomeFields? = null,
    val onEnter: WelcomeFields? = null,
) : WelcomeFields()

@Serializable
internal class WelcomeConfiguration(
    val textFormat: TextFormat? = null,
    val actionbarTextFormat: TextFormat? = null,
    val firstJoin: WelcomeFields? = null,
    val worlds: Map<String, WelcomeWorldFields> = emptyMap(),
) : WelcomeFields()

internal class WorldWelcomes(val onJoin: WelcomeContext, val onEnter: WelcomeContext)

internal class WelcomeContext(
    val path: String,
    val selection: SelectionStrategy,
    val avoidRepeats: Boolean,
    val enabled: Boolean,
    val weight: Double,
    val defaults: DisplayMessage,
    val variants: Map<String, WelcomeVariantFields>?,
    val entries: List<SelectionEntry<DisplayMessage>>,
) {
    val welcome = Welcome(entries, selection, avoidRepeats)

    // Keep unavailable identifiers in the selector's history across temporary disablement.
    fun isEnabled(entry: SelectionEntry<DisplayMessage>) = variants?.get(entry.id)?.enabled != false
    val enabledEntries = entries.filter(::isEnabled)

    fun warning(warning: SelectionWarning) = "welcome.yml: $path: ${warning.message} Set avoidRepeats: false for proportional selection."

    val weightWarning = if (selection == SelectionStrategy.WEIGHTED && avoidRepeats &&
        enabledEntries.size == 2 && enabledEntries[0].weight != enabledEntries[1].weight
    ) {
        warning(SelectionWarning.INEFFECTIVE_WEIGHTS)
    } else {
        null
    }
}

internal class WelcomeCatalog(
    file: WelcomeConfiguration,
    private val bars: BossBarsConfiguration,
    private val actionbars: ActionbarConfiguration,
) {
    val text = mutableListOf<ConfiguredText>()
    val bossBars = mutableListOf<BossBarPresentation>()
    val textFormat = file.textFormat
    val actionbarTextFormat = file.actionbarTextFormat ?: textFormat
    val default = resolve("welcome", file)
    val firstJoin = file.firstJoin?.let { resolve("welcome.firstJoin", it, default) } ?: default

    val worlds = file.worlds.mapValues { (world, settings) ->
        val path = "welcome.worlds.$world"
        val shared = resolve(path, settings, default)
        WorldWelcomes(
            settings.onJoin?.let { resolve("$path.onJoin", it, shared) } ?: shared,
            settings.onEnter?.let { resolve("$path.onEnter", it, shared) } ?: shared,
        )
    }

    private val enabledContexts = buildSet {
        add(default)
        add(firstJoin)
        for (world in worlds.values) {
            add(world.onJoin)
            add(world.onEnter)
        }
    }.filter { it.enabled }

    val enabledMessages = enabledContexts.flatMap { context -> context.enabledEntries.map { it.value } }
    val warnings = buildList {
        enabledContexts.mapNotNullTo(this) { it.weightWarning }
        if (!bars.enabled && enabledMessages.any { it.bossBar != null }) {
            add("welcome.yml: Boss bars are disabled in boss-bars.yml. Other Welcome displays remain available.")
        }
    }

    private fun resolve(path: String, fields: WelcomeFields, parent: WelcomeContext? = null): WelcomeContext {
        val direct = fields.title != null || fields.subtitle != null || fields.actionbar != null || fields.bossBar != null
        require(fields.variants == null || !direct) {
            "$path: move direct message fields into variants or remove variants"
        }
        val enabled = fields.enabled ?: parent?.enabled ?: true
        val weight = fields.weightAt(path, parent?.weight ?: 1.0)
        val defaults = fields.resolve(path, bars, actionbars, parent?.defaults ?: DisplayMessage(), allowEmptyActionbar = true)
        record(path, fields, defaults)
        val variants = if (direct) null else fields.variants ?: parent?.variants
        val entries = if (variants == null) {
            listOf(SelectionEntry("default", defaults, weight))
        } else {
            variants.map { (id, variant) ->
                val source = "$path.variants.$id"
                require(id.isNotBlank()) { "$source needs a non-blank variant identifier" }
                val message = variant.resolve(source, bars, actionbars, defaults, allowEmptyActionbar = true)
                require(
                    message.title != null || message.subtitle != null ||
                        message.actionbar != null || message.bossBar != null,
                ) {
                    "$source needs a Title, subtitle, Actionbar or Boss bar"
                }
                if (fields.variants != null) record(source, variant, message)
                SelectionEntry(id, message, variant.weightAt(source, weight))
            }
        }
        val strategy = fields.selection?.let { name ->
            requireNotNull(SelectionStrategy.entries.find { it.name.equals(name, ignoreCase = true) }) {
                "$path.selection has unknown strategy '$name'"
            }
        } ?: parent?.selection ?: SelectionStrategy.RANDOM
        val avoidRepeats = fields.avoidRepeats ?: parent?.avoidRepeats ?: true
        return WelcomeContext(path, strategy, avoidRepeats, enabled, weight, defaults, variants, entries)
    }

    private fun record(path: String, fields: MessageFields, message: DisplayMessage) {
        text += fields.configuredText(path, message)
        message.bossBar?.let { bossBars += it.displays.base }
    }

    private fun WelcomeVariantFields.weightAt(path: String, default: Double): Double {
        val value = weight ?: default
        require(value.isFinite() && value > 0) { "$path.weight must be positive and finite" }
        return value
    }
}
