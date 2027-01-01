package dev.tarkan.titlemanager.simulation

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class HudCaptureTest {
    private val sample = File(System.getProperty("captureExamples"))

    @Test
    fun `capture replays only past inputs for the selected recipient and preserves both streams`(@TempDir folder: File) {
        for ((recipient, title) in mapOf("Alice" to "Hello", "Bob" to "World")) {
            val output = folder.resolve(recipient)
            captureHud(sample.resolve("design"), sample.resolve("two-players.json"), recipient, "1.20.4", "1.20.4", 7, output)
            fun read(name: String) = Json.parseToJsonElement(output.resolve("$name.json").readText()).jsonObject
            assertEquals(0, read("diagnostics").getValue("exitCode").jsonPrimitive.int)
            val state = read("frame")
            assertEquals(title, state.getValue("title").jsonPrimitive.content)
            assertEquals(recipient, state.getValue("subtitle").jsonPrimitive.content)
            assertEquals(0.5, state.getValue("opacity").jsonPrimitive.double)
            val packets = read("packets").getValue("packets").jsonArray.map { it.jsonObject }
            // Compare the wire payloads to CraftPlayer's independent NBT writer capture.
            val hello = helloReferences.single { it.version == "1.20.4" && it.adapter == "bukkit-api" }.packets[1]
            val titles = packets.filter { it.getValue("id").jsonPrimitive.int == 0x63 }
            assertEquals(listOf(5, 5), titles.map { it.getValue("tick").jsonPrimitive.int })
            assertEquals(
                mapOf("Alice" to hello.drop(2), "Bob" to hello.drop(2).replace("48656c6c6f", "576f726c64")),
                titles.associate { it.getValue("recipient").jsonPrimitive.content to it.getValue("payload").jsonPrimitive.content },
            )
        }
    }

    @Test
    fun `a local design retains formatted text and inline objects beside the open roster`(@TempDir folder: File) {
        val design = folder.resolve("design").apply { mkdir() }
        design.resolve("config.yml").writeText("schemaVersion: 1\nmode: standard")
        design.resolve("player-list.yml").writeText("header: 'Viewing as %{name}'")
        design.resolve("sidebar.yml").writeText(
            """
            title: '<gold>Account'
            rows:
              - {text: '<sprite:particles:heart> Health', value: '%{health}'}
            """.trimIndent(),
        )
        val script = folder.resolve("list.json")
        val inputs = Json.parseToJsonElement(sample.resolve("two-players.json").readText()).jsonObject
        script.writeText(JsonObject(inputs + ("playerListOpen" to JsonPrimitive(true))).toString())
        val output = folder.resolve("out")
        captureHud(design, script, "Alice", "1.21.11", "1.21.11", 7, output)
        val frame = Json.parseToJsonElement(output.resolve("frame.json").readText()).jsonObject
        val list = frame.getValue("playerList").jsonObject
        assertEquals("Viewing as Alice", list.getValue("header").jsonPrimitive.content)
        val footer = list.getValue("footer").jsonPrimitive.content
        assertContains(footer, "§7World time: §b")
        assertContains(footer, "§7Server time: §b")
        assertContains(footer, "§b2§7/§b20§7 Online Players")
        val players = list.getValue("columns").jsonArray.single().jsonArray
        assertEquals(listOf("Alice", "Bob"), players.map { it.jsonObject.getValue("name").jsonPrimitive.content })
        val board = frame.getValue("sidebar").jsonObject
        assertEquals("§6Account", board.getValue("title").jsonPrimitive.content)
        val row = board.getValue("rows").jsonArray.single().jsonObject
        assertContains(row.getValue("textRuns").toString(), "heart")
        assertEquals("20", row.getValue("value").jsonPrimitive.content)
        assertEquals(3, design.listFiles()!!.size)
    }
}
