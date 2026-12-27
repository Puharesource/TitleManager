package dev.tarkan.titlemanager.minecraft.authoring

import dev.tarkan.titlemanager.minecraft.formatting.TextMode

private val variantKeys = messageKeys + setOf("enabled", "weight")
private val contextKeys = variantKeys + setOf("selection", "avoidRepeats", "variants")
private val worldKeys = contextKeys + setOf("onJoin", "onEnter")
private val welcomeKeys = contextKeys + setOf("textFormat", "actionbarTextFormat", "firstJoin", "worlds", "extensions")

class WelcomeSource(val source: SourceValue) {
    fun resolve(library: MessageLibrary): ResolvedWelcomes = WelcomeResolver(library).resolve(source)
}

private class WelcomeResolver(private val library: MessageLibrary) {
    private val authored = mutableListOf<ResolvedMessage>()

    fun resolve(source: SourceValue): ResolvedWelcomes {
        val fields = source.settings(welcomeKeys)
        val main = context("welcome", source, fields, null)
        val firstJoin = fields["firstJoin"]?.let { context("welcome.firstJoin", it, it.settings(contextKeys), main) } ?: main
        val worlds = fields["worlds"]?.mapping().orEmpty().mapValues { (id, world) ->
            val path = "welcome.worlds.$id"
            val settings = world.settings(worldKeys)
            val shared = context(path, world, settings, main)
            fun event(key: String) = settings[key]?.let { context("$path.$key", it, it.settings(contextKeys), shared) } ?: shared
            WorldWelcomes(event("onJoin"), event("onEnter"))
        }
        val mode = fields["textFormat"]?.textMode()
        return ResolvedWelcomes(mode, fields["actionbarTextFormat"]?.textMode() ?: mode, main, firstJoin, worlds, authored)
    }

    private fun context(path: String, node: SourceValue, settings: Map<String, SourceValue>, parent: WelcomeContext?): WelcomeContext {
        val direct = displayKeys.any { it in settings }
        if (direct && "variants" in settings) node.conflict("settings.conflict", "$path: move direct message fields into variants or remove variants")
        val weight = settings["weight"]?.weight() ?: parent?.weight ?: 1.0
        val defaults = library.resolve(path, settings, parent?.defaults, welcome = true)
        authored += defaults
        val variants = if (direct) null else settings["variants"]?.mapping() ?: parent?.sources
        val entries = variants?.mapValues { (id, value) ->
            variant(path, id, value, defaults, weight, "variants" in settings)
        } ?: mapOf("default" to WelcomeVariant(true, weight, defaults))
        return WelcomeContext(
            path,
            settings["enabled"]?.boolean() ?: parent?.enabled ?: true,
            settings["selection"]?.selection() ?: parent?.selection ?: MessageSelection.RANDOM,
            settings["avoidRepeats"]?.boolean() ?: parent?.avoidRepeats ?: true,
            entries,
            defaults,
            weight,
            variants,
        )
    }

    private fun variant(
        path: String,
        id: String,
        value: SourceValue,
        defaults: ResolvedMessage,
        weight: Double,
        local: Boolean,
    ): WelcomeVariant {
        if (id.isBlank()) value.fail("Use a non-blank variant identifier")
        val variant = value.settings(variantKeys)
        val message = library.resolve("$path.variants.$id", variant, defaults, welcome = true)
        if (message.title == null && message.subtitle == null && message.actionbar == null && message.bossBar == null) {
            value.fail("A variant needs a Title, subtitle, Actionbar or Boss bar")
        }
        if (local) authored += message
        return WelcomeVariant(variant["enabled"]?.boolean() ?: true, variant["weight"]?.weight() ?: weight, message)
    }
}

class ResolvedWelcomes internal constructor(
    val textFormat: TextMode?,
    val actionbarTextFormat: TextMode?,
    val default: WelcomeContext,
    val firstJoin: WelcomeContext,
    val worlds: Map<String, WorldWelcomes>,
    val authored: List<ResolvedMessage>,
)

class WorldWelcomes internal constructor(val onJoin: WelcomeContext, val onEnter: WelcomeContext)

class WelcomeContext internal constructor(
    val path: String,
    val enabled: Boolean,
    val selection: MessageSelection,
    val avoidRepeats: Boolean,
    val variants: Map<String, WelcomeVariant>,
    internal val defaults: ResolvedMessage,
    internal val weight: Double,
    internal val sources: Map<String, SourceValue>?,
)

class WelcomeVariant internal constructor(val enabled: Boolean, val weight: Double, val message: ResolvedMessage)
