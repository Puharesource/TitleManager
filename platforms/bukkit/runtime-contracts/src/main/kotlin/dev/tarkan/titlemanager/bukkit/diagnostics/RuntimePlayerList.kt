package dev.tarkan.titlemanager.bukkit.diagnostics

import dev.tarkan.titlemanager.bukkit.runtime.hudTextSerializer
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer
import net.kyori.adventure.text.serializer.json.JSONOptions
import org.bukkit.entity.Player

// The legacy server parser rejects top-level string literals, including an empty field.
val packetJson by lazy {
    GsonComponentSerializer.builder()
        .editOptions { it.value(JSONOptions.EMIT_COMPACT_TEXT_COMPONENT, false) }
        .build()
}

/**
 * One display session. Keep just the last rendered and immutable adapter value
 * per field. The protocol always sends both values, including an empty field.
 */
class RuntimePlayerList<T : Any>(
    private val convert: (String) -> T,
    private val deliver: (Player, T, T) -> Unit,
) {
    private val header = Field()
    private val footer = Field()

    fun update(headerText: String, footerText: String): Boolean {
        val headerChanged = header.update(headerText)
        val footerChanged = footer.update(footerText)
        return headerChanged || footerChanged
    }

    fun send(player: Player) {
        // A delayed handoff may have advanced back to the last sent frame.
        if (header.sent == header.value && footer.sent == footer.value) return
        deliver(player, header.value, footer.value)
        header.sent = header.value
        footer.sent = footer.value
    }

    private inner class Field {
        private var rendered: String? = null
        var sent: T? = null
        lateinit var value: T
            private set

        fun update(text: String): Boolean {
            if (text == rendered) return false
            val next = convert(text)
            val changed = rendered == null || value != next
            rendered = text
            value = next
            return changed
        }
    }

    companion object {
        // Compare and reuse immutable JSON. Native packet components can be mutable
        // and must still be constructed on the adapter's delivery thread.
        fun json(parse: (String) -> Component, deliver: (Player, String, String) -> Unit): RuntimePlayerList<String> {
            val serializer = packetJson
            return RuntimePlayerList({ text ->
                val component = parse(text)
                val canonical = hudTextSerializer.serialize(component)
                serializer.serialize(if (canonical == text) component else hudTextSerializer.deserialize(canonical))
            }, deliver)
        }
    }
}
