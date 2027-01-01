package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.Replay
import dev.tarkan.titlemanager.hud.ReplayClock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import java.io.File

/** Only the public sample is recorded. Private captures never write to the website. */
fun main(args: Array<String>) {
    val output = File(args[1])
    val version = "1.20.4"
    val player = "Alice"
    val trace = withScenarioFiles(emptyMap()) { fresh ->
        captureHud(fresh, File(args[0]), player, version, version, 119, output)
    }
    BenchmarkWorkload("shipped", 1).run { inputs ->
        output.resolve("workload.json").writeText(Json.encodeToString<Map<String, String>>(inputs.toSortedMap()))
    }
    val clock = ReplayClock(trace.tickDurations)
    val replay = Replay(version, clock, player, 0)
    replay.client.playerListOpen = true
    val frames = buildJsonArray {
        var index = 0
        for (tick in 0L..trace.tick) {
            while (index < trace.packets.size && trace.packets[index].tick <= tick) {
                replay.receive(index, trace.packets[index])
                index++
            }
            replay.advanceToMillis(clock.millisAt(tick).toDouble())
            add(replay.client.websiteFrame())
        }
    }
    output.resolve("frames.json").writeText(frames.toString())
}
