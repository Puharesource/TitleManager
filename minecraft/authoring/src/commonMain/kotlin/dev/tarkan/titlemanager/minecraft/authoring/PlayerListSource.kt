package dev.tarkan.titlemanager.minecraft.authoring

import dev.tarkan.titlemanager.minecraft.formatting.TextMode

private val listFields = setOf("enabled", "updateIntervalMilliseconds", "header", "footer")
private val rootFields = listFields + setOf("worlds", "textFormat", "extensions")

class PlayerListSource(val source: SourceValue) {
    private val fields = source.mapping(rootFields)
    val textFormat = fields["textFormat"]?.optional()?.textMode()

    fun resolve(global: TextMode): ResolvedPlayerLists = resolve(global, inheritWorlds = false)

    /** Versioned designs inherit omitted fields. Older files replace each layout, including an implicit Nether world. */
    fun resolve(global: TextMode, inheritWorlds: Boolean): ResolvedPlayerLists {
        val mode = textFormat ?: global
        val main = ResolvedPlayerList(fields, source.location, modernText = inheritWorlds && mode != TextMode.LEGACY)
        val parent = main.takeIf { inheritWorlds }
        val worlds = fields["worlds"]?.mapping()?.mapValues { (_, world) ->
            ResolvedPlayerList(world.mapping(listFields), world.location, parent)
        } ?: if (inheritWorlds) emptyMap() else mapOf("world_nether" to ResolvedPlayerList(emptyMap(), source.location))
        return ResolvedPlayerLists(mode, main, worlds)
    }
}

class ResolvedPlayerLists internal constructor(
    val mode: TextMode,
    val main: ResolvedPlayerList,
    val worlds: Map<String, ResolvedPlayerList>,
) {
    val activeFields = (listOf(main) + worlds.values).filter { it.enabled }.flatMap { listOf(it.header, it.footer) }.distinct()
}

private const val LEGACY_FOOTER = "\n&7World time: &b%{12h-world-time}\n&7Server time: &b%{server-time}\n\n" +
    "\${right-to-left} &b%{online}&7/&b%{max} &7Online Players \${left-to-right}"
private const val MODERN_FOOTER = "\n<gray>World time: <aqua>%{12h-world-time}</aqua></gray>\n" +
    "<gray>Server time: <aqua>%{server-time}</aqua></gray>\n\n" +
    "\${right-to-left} <gray><aqua>%{safe-online}</aqua>/<aqua>%{max}</aqua> Online Players</gray> \${left-to-right}"

class ResolvedPlayerList internal constructor(
    fields: Map<String, SourceValue>,
    at: SourceLocation,
    parent: ResolvedPlayerList? = null,
    modernText: Boolean = false,
) {
    val enabled: Boolean = fields["enabled"]?.boolean() ?: parent?.enabled ?: true
    val updateIntervalMilliseconds: Long = fields["updateIntervalMilliseconds"]?.interval() ?: parent?.updateIntervalMilliseconds ?: 50L
    val header: SourceValue.Scalar = fields["header"]?.textField() ?: parent?.header ?: at.defaultField("header", "\n\${shine:[0;2;0][0;25;0][0;25;0][&3;&b]My Server}\n")
    val footer: SourceValue.Scalar = fields["footer"]?.textField() ?: parent?.footer ?: at.defaultField("footer", if (modernText) MODERN_FOOTER else LEGACY_FOOTER)
}

internal fun SourceLocation.defaultField(key: String, text: String): SourceValue.Scalar {
    val field = if (path.isEmpty()) key else "$path.$key"
    return SourceValue.Scalar(SourceLocation(name, field, null, null), text)
}

internal fun SourceValue.optional() = takeUnless { it is SourceValue.Null }

internal fun SourceValue.textField(): SourceValue.Scalar {
    text()
    return this as SourceValue.Scalar
}

internal fun SourceValue.textMode() = TextMode.entries.find { it.name.lowercase() == text() } ?: fail("Expected legacy, mixed or minimessage")

internal fun SourceValue.interval() = long().also {
    if (it <= 0) fail("duration.invalid", "Update interval must be greater than zero milliseconds", "Use a whole number above zero")
}
