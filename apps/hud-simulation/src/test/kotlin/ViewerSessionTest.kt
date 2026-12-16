package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.Client
import dev.tarkan.titlemanager.hud.Packet
import kotlinx.serialization.json.*
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ViewerSessionTest {
    @Test
    fun `a failed reload preserves animation files used by subsequent title commands`() {
        val folder = createTempDirectory().toFile()
        try {
            val animation = folder.resolve("animations/greeting.txt")
            animation.parentFile.mkdirs()
            animation.writeText("[0;20;0]Before")
            val session = ViewerSession("Hello", folder)
            animation.writeText("[0;20;0]After")
            val config = folder.resolve("advanced.yml")
            config.writeText("usingConfig: [")
            val failure = assertFailsWith<IllegalStateException> {
                session.submit(buildJsonObject { put("action", "reload") })
            }
            assertContains(failure.message.orEmpty(), "advanced.yml")
            assertEquals("Before", session.greeting())
            config.writeText("usingConfig: false")
            session.submit(buildJsonObject { put("action", "reload") })
            assertEquals("After", session.greeting())
        } finally {
            folder.deleteRecursively()
        }
    }

    private fun ViewerSession.greeting(): String? {
        val response = submit(buildJsonObject {
            put("action", "run")
            put("command", "/tm title msg Alice \${greeting}")
        })
        val client = Client(response.getValue("version").jsonPrimitive.content)
        for (packet in response.getValue("packets").jsonArray) {
            val data = packet.jsonObject
            client.receive(Packet(
                data.getValue("tick").jsonPrimitive.long,
                data.getValue("recipient").jsonPrimitive.content,
                data.getValue("id").jsonPrimitive.int,
                data.getValue("payload").jsonPrimitive.content.hexToByteArray()
            ))
        }
        return client.title
    }
}
