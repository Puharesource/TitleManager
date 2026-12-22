package dev.tarkan.titlemanager.minecraft.authoring

import dev.tarkan.titlemanager.minecraft.formatting.TextMode

private val listFields = setOf("enabled", "updateIntervalMilliseconds", "header", "footer")
private val rootFields = listFields + setOf("worlds", "textFormat", "extensions")

class PlayerListSource(val source: SourceValue) {
    private val fields = source.mapping(rootFields)
    val textFormat = fields["textFormat"]?.optional()?.textMode()

    fun resolve(global: TextMode): ResolvedPlayerLists {
        val main = ResolvedPlayerList(fields, source.location)
        // Existing world layouts replace the entire list. An explicit empty map drops the implicit Nether layout.
        val worlds = fields["worlds"]?.mapping()?.mapValues { (_, world) ->
            ResolvedPlayerList(world.mapping(listFields), world.location)
        } ?: mapOf("world_nether" to ResolvedPlayerList(emptyMap(), source.location))
        return ResolvedPlayerLists(textFormat ?: global, main, worlds)
    }
}

class ResolvedPlayerLists internal constructor(
    val mode: TextMode,
    val main: ResolvedPlayerList,
    val worlds: Map<String, ResolvedPlayerList>,
) {
    val activeFields = (listOf(main) + worlds.values).filter { it.enabled }.flatMap { listOf(it.header, it.footer) }
}

class ResolvedPlayerList internal constructor(fields: Map<String, SourceValue>, at: SourceLocation) {
    val enabled = fields["enabled"]?.boolean() ?: true
    val updateIntervalMilliseconds = fields["updateIntervalMilliseconds"]?.interval() ?: 50L
    val header = fields["header"]?.textField() ?: at.defaultField("header", "\n\${shine:[0;2;0][0;25;0][0;25;0][&3;&b]My Server}\n")
    val footer = fields["footer"]?.textField() ?: at.defaultField(
        "footer",
        "\n&7World time: &b%{12h-world-time}\n&7Server time: &b%{server-time}\n\n\${right-to-left} &b%{online}&7/&b%{max} &7Online Players \${left-to-right}",
    )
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
