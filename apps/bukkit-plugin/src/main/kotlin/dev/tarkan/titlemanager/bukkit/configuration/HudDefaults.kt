package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilityStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeVersionModule
import dev.tarkan.titlemanager.bukkit.diagnostics.UnsupportedRuntimeVersionModule
import it.krzeminski.snakeyaml.engine.kmp.common.ScalarStyle
import it.krzeminski.snakeyaml.engine.kmp.nodes.MappingNode
import it.krzeminski.snakeyaml.engine.kmp.nodes.ScalarNode
import it.krzeminski.snakeyaml.engine.kmp.nodes.Tag

private const val STATIC_BRAND = "<aqua><bold>Skyhaven</bold></aqua>"

/** Adapt only missing, modern documents. Authored requests still go through runtime validation. */
internal class HudDefaults(module: RuntimeVersionModule? = null) {
    private val unavailable = module?.capabilities.orEmpty().filter { it.status == RuntimeCapabilityStatus.UNAVAILABLE }.associateBy { it.name }
    private val customTiming = module?.supportsTitleTiming != false
    private val unsupported = module is UnsupportedRuntimeVersionModule
    var glacierAvailable = true
    val notices = mutableListOf<String>()

    fun adapt(file: String, source: String): String {
        if (unsupported) return source
        val capability = when (file) {
            ConfigurationFiles.PLAYER_LIST_CONFIGURATION_FILE_NAME -> RuntimeCapability.PLAYER_LIST
            ConfigurationFiles.SCOREBOARD_CONFIGURATION_FILE_NAME -> RuntimeCapability.SIDEBAR
            ConfigurationFiles.WELCOME_CONFIGURATION_FILE_NAME -> RuntimeCapability.TITLES
            else -> return source
        }
        val missing = unavailable[capability]
        val staticHeader = capability == RuntimeCapability.PLAYER_LIST && !glacierAvailable
        if (missing != null || staticHeader) {
            val root = parseMapping(source)
            val reasons = mutableListOf<String>()
            if (missing != null) {
                root.remove("enabled")
                root.put("enabled", ScalarNode(Tag.BOOL, "false", ScalarStyle.PLAIN))
                reasons += "Disabled because $capability is unavailable. ${missing.detail}"
            }
            if (staticHeader) {
                root.remove("header")
                root.put("header", quotedText(STATIC_BRAND))
                reasons += "Using a static header because gradients.yml has no glacier palette."
            }
            return explain(file, reasons.joinToString(" "), root)
        }
        if (capability != RuntimeCapability.TITLES || (customTiming && RuntimeCapability.ACTIONBAR !in unavailable)) return source
        return welcome(file, source)
    }

    private fun welcome(file: String, source: String): String {
        val root = parseMapping(source)
        val reasons = mutableListOf<String>()
        if (RuntimeCapability.ACTIONBAR in unavailable) {
            root.remove("actionbar")
            reasons += "The Welcome Actionbar is unavailable on this server."
        }
        if (!customTiming) {
            root.remove("timings")
            // Repeated Title packets on this path restart Minecraft's default fade.
            root.mapping("variants").mapping("greeting").apply {
                remove("title")
                put("title", quotedText(STATIC_BRAND))
            }
            reasons += "Using a static Title because custom timing is unavailable."
        }
        return explain(file, reasons.joinToString(" "), root)
    }

    private fun explain(file: String, reason: String, root: MappingNode): String {
        notices += "$file: $reason"
        return "# $reason\n" + root.renderYaml()
    }

    private fun MappingNode.remove(key: String) {
        value = value.filterNot { (it.keyNode as ScalarNode).value == key }
        for (pair in value) (pair.valueNode as? MappingNode)?.remove(key)
    }
}
