package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.Client
import dev.tarkan.titlemanager.text.InlineObject
import dev.tarkan.titlemanager.text.RichText
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Keep the packet decoder's plain representation alongside typed runs. Literal tags stay text. */
private fun JsonObjectBuilder.field(key: String, text: String?, rich: RichText?) {
    put(key, text)
    if (rich == null) return
    putJsonArray("${key}Runs") {
        for ((content, style, _, image) in rich.runs()) {
            addJsonObject {
                put("text", content)
                style.color?.let { put("color", it) }
                style.shadow?.let { put("shadow", it.argb) }
                if (style.bold == true) put("bold", true)
                if (style.italic == true) put("italic", true)
                if (style.underlined == true) put("underlined", true)
                if (style.strikethrough == true) put("strikethrough", true)
                when (image) {
                    is InlineObject.Sprite -> {
                        put("sprite", image.source)
                        put("atlas", image.atlas)
                    }

                    is InlineObject.PlayerHead -> {
                        put("head", image.source)
                        put("hat", image.hat)
                    }

                    else -> Unit
                }
            }
        }
    }
}

internal fun Client.websiteFrame() = buildJsonObject {
    field("title", title, richTitle)
    field("subtitle", subtitle, richSubtitle)
    put("opacity", opacity)
    field("action", actionbar, richActionbar)
    put("actionOpacity", actionbarOpacity)
    sidebar?.let { board ->
        putJsonObject("sidebar") {
            field("title", board.title, board.richTitle)
            putJsonArray("rows") {
                for (row in board.rows) {
                    addJsonObject {
                        field("text", row.text, row.richText)
                        field("value", row.value, row.richValue)
                    }
                }
            }
        }
    }
    putJsonArray("bars") {
        for (bar in bossBars) {
            addJsonObject {
                field("text", bar.text, bar.richText)
                put("color", bar.color)
                put("progress", bar.progress)
                put("segments", bar.style.substringAfter('_').toIntOrNull())
            }
        }
    }
    playerList?.let { list ->
        putJsonObject("playerList") {
            field("header", list.header, list.richHeader)
            field("footer", list.footer, list.richFooter)
            putJsonArray("columns") {
                for (column in list.columns) {
                    addJsonArray {
                        for (player in column) {
                            addJsonObject {
                                put("name", player.name)
                                put("ping", player.ping)
                            }
                        }
                    }
                }
            }
        }
    }
}
