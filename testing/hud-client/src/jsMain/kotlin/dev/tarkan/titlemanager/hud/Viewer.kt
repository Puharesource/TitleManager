package dev.tarkan.titlemanager.hud

import dev.tarkan.titlemanager.text.InlineObject
import dev.tarkan.titlemanager.text.RichText
import kotlinx.serialization.json.Json
import kotlin.js.json

@OptIn(ExperimentalJsExport::class)
@JsExport
class BrowserClock(changes: String) {
    internal val clock = ReplayClock(Json.decodeFromString<Map<Long, Long>>(changes))

    fun tickTimes(end: Int) = DoubleArray(end + 1) { clock.millisAt(it.toLong()).toDouble() }
}

private fun ScoreFormat.inspect() = when (this) {
    ScoreFormat.Blank -> json("type" to "blank")
    is ScoreFormat.Fixed -> json("type" to "fixed", "text" to text)
    is ScoreFormat.Styled -> json("type" to "styled", "style" to style)
}

private fun RichText?.browserRuns(): dynamic = this?.runs()?.map { (text, style, _, image) ->
    json(
        "image" to when (image) {
            is InlineObject.Sprite -> json("sprite" to image.source, "atlas" to image.atlas)
            is InlineObject.PlayerHead -> json("player" to image.source, "hat" to image.hat)
            else -> null
        },
        "text" to text, "color" to style.color, "font" to style.font, "shadow" to style.shadow?.argb,
        "bold" to style.bold, "italic" to style.italic, "underlined" to style.underlined,
        "strikethrough" to style.strikethrough, "obfuscated" to style.obfuscated,
    )
}?.toTypedArray()

/** Keep the packet parser and state machine in commonMain, including in the viewer. */
@OptIn(ExperimentalJsExport::class)
@JsExport
class BrowserClient(version: String, clock: BrowserClock, recipient: String, firstPacket: Int) {
    private val replay = Replay(version, clock.clock, recipient, firstPacket)
    private val client = replay.client
    fun playerList(open: Boolean): dynamic {
        client.playerListOpen = open
        return client.playerList?.let { list ->
            json(
                "header" to list.header,
                "footer" to list.footer,
                "headerRuns" to list.richHeader.browserRuns(),
                "footerRuns" to list.richFooter.browserRuns(),
                "columns" to list.columns.map { column ->
                    column.map { json("name" to it.name, "ping" to it.ping) }.toTypedArray()
                }.toTypedArray(),
            )
        }
    }

    val bossBarEffects: dynamic get() = client.bossBarEffects.let {
        json("darkenSky" to it.darkenSky, "playMusic" to it.playMusic, "fog" to it.fog)
    }

    val bossBars: dynamic get() = client.bossBars.map {
        json(
            "text" to it.text,
            "runs" to it.richText.browserRuns(),
            "progress" to it.progress,
            "color" to it.color,
            "segments" to it.segments,
        )
    }.toTypedArray()

    val sidebar: dynamic get() = client.sidebar?.let { sidebar ->
        json(
            "title" to sidebar.title,
            "titleRuns" to sidebar.richTitle.browserRuns(),
            "rows" to sidebar.rows.map {
                json(
                    "text" to it.text,
                    "score" to it.score,
                    "value" to it.value,
                    "textRuns" to it.richText.browserRuns(),
                    "valueRuns" to it.richValue.browserRuns(),
                )
            }.toTypedArray(),
        )
    }
    val actionbar get() = client.actionbar
    val actionbarOpacity get() = client.actionbarOpacity
    val title get() = client.title
    val titleRuns: dynamic get() = client.richTitle.browserRuns()
    val subtitleRuns: dynamic get() = client.richSubtitle.browserRuns()
    val actionbarRuns: dynamic get() = client.richActionbar.browserRuns()
    val subtitle get() = client.subtitle
    val opacity get() = client.opacity

    fun guiScale(width: Int, height: Int, requested: Int) = client.guiScale(width, height, requested)

    fun advanceToMillis(elapsed: Double) = replay.advanceToMillis(elapsed)

    fun receive(index: Int, tick: Double, recipient: String, id: Int, payload: String): dynamic {
        val packet = Packet(tick.toLong(), recipient, id, payload.hexToByteArray())
        // Past connections and other recipients remain inspectable.
        return when (val decoded = replay.receive(index, packet) ?: client.decode(packet)) {
            is PlayerListPacket.HeaderFooter -> json(
                "type" to "Header/footer",
                "header" to decoded.header,
                "footer" to decoded.footer,
            )

            is PlayerListPacket.Add -> json(
                "type" to "Add players",
                "players" to decoded.players.map { (id, player) ->
                    json("uuid" to id, "name" to player.name, "ping" to player.ping)
                }.toTypedArray(),
            )

            is PlayerListPacket.Latency -> json(
                "type" to "Latency",
                "updates" to decoded.updates.map { (id, ping) ->
                    json("uuid" to id, "ping" to ping)
                }.toTypedArray(),
            )

            is PlayerListPacket.Remove -> json("type" to "Remove players", "ids" to decoded.ids.toTypedArray())

            is BossBarPacket -> json("type" to "Boss bar", "id" to decoded.id, "change" to decoded.toString())

            is SidebarPacket.Display -> json("type" to "Display objective", "slot" to decoded.slot, "name" to decoded.name)

            is SidebarPacket.Objective -> json(
                "type" to "Objective",
                "mode" to decoded.mode,
                "name" to decoded.name,
                "title" to decoded.title,
                "blank" to decoded.blank,
                "format" to decoded.format?.inspect(),
            )

            is SidebarPacket.Team -> json(
                "type" to "Team",
                "mode" to decoded.mode,
                "name" to decoded.name,
                "prefix" to decoded.prefix,
                "suffix" to decoded.suffix,
                "entries" to decoded.entries.toTypedArray(),
            )

            is SidebarPacket.Score -> json(
                "type" to if (decoded.value == null) "Reset score" else "Score",
                "entry" to decoded.entry,
                "objective" to decoded.objective,
                "score" to decoded.value,
                "display" to decoded.display,
                "blank" to decoded.blank,
                "format" to decoded.format?.inspect(),
            )

            is ActionbarPacket -> json("type" to "Actionbar", "text" to decoded.text).apply {
                decoded.position?.let { this["position"] = it }
            }

            is TitlePacket.Title -> json("type" to "Title", "text" to decoded.text)

            is TitlePacket.Subtitle -> json("type" to "Subtitle", "text" to decoded.text)

            is TitlePacket.Clear -> json("type" to "Clear titles", "reset" to decoded.reset)

            is TitlePacket.Times -> json(
                "type" to "Title times",
                "fadeIn" to decoded.fadeIn,
                "stay" to decoded.stay,
                "fadeOut" to decoded.fadeOut,
            )
        }
    }
}

internal val BossBar.segments: Int? get() = style.substringAfter('_').toIntOrNull()
