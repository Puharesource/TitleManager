package dev.tarkan.titlemanager.simulation

import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.awt.Desktop
import java.io.File

fun main(args: Array<String>) {
    val directory = File(args[0])
    val traces = listOf("1.8.8", "1.20.4").map { version -> runTitle(version, args[1]) }
    val data = buildJsonArray {
        for (trace in traces) add(buildJsonObject {
            put("version", trace.version)
            put("adapter", trace.adapter)
            put("packets", buildJsonArray {
                for (packet in trace.packets) add(buildJsonObject {
                    put("tick", packet.tick)
                    put("recipient", packet.recipient)
                    put("id", packet.id)
                    put("payload", packet.payload.toHexString())
                })
            })
        })
    }
    directory.resolve("traces.js").writeText("window.traces = $data;\n")
    for (trace in traces) {
        println("${trace.version} (${trace.adapter}) received ${trace.client("Alice").title}")
    }
    val viewer = directory.resolve("index.html").toURI()
    println("Open $viewer")
    if (args[2].toBoolean() && Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
        Desktop.getDesktop().browse(viewer)
    }
}
