package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.Client
import dev.tarkan.titlemanager.hud.Packet
import kotlinx.serialization.json.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ViewerPackageTest {
    private val welcome = """
        delayMilliseconds: 0
        title: 'Back %{name}'
        firstJoin:
          delayMilliseconds: 0
          title: 'First %{name}'
    """.trimIndent()

    @Test
    fun freshPackageRunsBothVisitsWithPluginDefaultsOnEachVersion() {
        val zip = archive("welcome-title.yml" to welcome)
        for (version in listOf("1.20.4", "1.8.8")) {
            val result = previewPackage(request(zip, version))
            assertEquals("First Alice", result.client("Alice").title)
            assertEquals("Back Bob", result.client("Bob").title)
            assertContains(result.getValue("defaults").jsonArray, JsonPrimitive("advanced.yml"))
            assertEquals(welcome, result.getValue("files").jsonObject.getValue("welcome-title.yml").jsonPrimitive.content)
        }
    }

    @Test
    fun focusedChangesResolveAnimationsAndRetainTheBaseline() {
        val zip = archive("animations/banner.txt" to "[0;60;0]Festival")
        val changes = request(zip).toMutableMap().apply { put("mode", JsonPrimitive("focused")) }
        val error = assertFailsWith<IllegalArgumentException> { previewPackage(JsonObject(changes)) }
        assertContains(error.message.orEmpty(), "baseline")
        val baseline = archive(
            "welcome-title.yml" to welcome,
            "welcome-actionbar.yml" to "delayMilliseconds: 0\ntitle: '\${banner}'",
            "animations/banner.txt" to "[0;60;0]Yesterday"
        )
        changes["baseline"] = JsonPrimitive(baseline)
        val bob = previewPackage(JsonObject(changes)).client("Bob")
        assertEquals("Back Bob", bob.title)
        assertEquals("Festival", bob.actionbar)
    }

    @Test
    fun rejectsDeclinedAndUnsafePackagesBeforeReplay() {
        val declined = request("never decode this") + ("consent" to JsonPrimitive(false))
        val failure = assertFailsWith<IllegalArgumentException> { previewPackage(JsonObject(declined)) }
        assertContains(failure.message.orEmpty(), "consent")
        for ((archive, diagnostic) in listOf(
            archive("../welcome-title.yml" to welcome) to "Unsafe",
            archive("animations/../welcome-title.yml" to welcome) to "Unsafe",
            archive("animations/banner.txt" to "One", "animations/BANNER.txt" to "Two") to "Duplicate",
            archive("welcome-title.yml" to "#".repeat(65537)) to "64 KiB",
            archive("welcome-title.yml" to "") to "empty",
            "bm90IFpJUA==" to "ZIP"
        )) {
            val error = assertFailsWith<IllegalArgumentException> { previewPackage(request(archive)) }
            assertContains(error.message.orEmpty(), diagnostic)
        }
    }

    @Test
    fun replayUsesSelectedWorldAndSimulatedProvidersBeyondTenSeconds() {
        val zip = archive("welcome-title.yml" to "stay: 400\ntitle: '%{world} %hud_rank% %{balance}'")
        val response = previewPackage(JsonObject(request(zip) + mapOf(
            "returningWorld" to JsonPrimitive("Isle"),
            "seconds" to JsonPrimitive(15),
            "tick" to JsonPrimitive(267)
        )))
        assertEquals("Isle Guest 7", response.client("Bob").title)
    }

    @Test
    fun malformedYamlOrMissingAnimationDoesNotReplaceTheWorkingReplay() {
        val working = request(archive("welcome-title.yml" to welcome))
        val original = previewPackage(working)
        for ((content, diagnostic) in listOf(
            "title: [" to "welcome-title.yml",
            "worlds:\n  volcano:\n    title: '\${absent}'" to "absent"
        )) {
            val invalid = request(archive("welcome-title.yml" to content))
            val error = assertFailsWith<IllegalArgumentException> { previewPackage(invalid) }
            assertContains(error.message.orEmpty(), diagnostic)
        }
        assertEquals("Back Bob", original.client("Bob").title)
        assertEquals("Back Bob", previewPackage(working).client("Bob").title)
    }

    @Test
    fun fullInstallationShowsTheSameDanishWelcomeAndAnimatedHeaderAsTheViewer() {
        val folder = File(System.getProperty("hudExamples"), "designs/ravnborg")
        val entries = folder.walk().filter { it.isFile }.map {
            it.relativeTo(folder).invariantSeparatorsPath to it.readText()
        }.toList()
        val zip = archive(*entries.toTypedArray())
        val result = previewPackage(JsonObject(request(zip) + ("tick" to JsonPrimitive(73))))
        val alice = result.client("Alice").apply { playerListOpen = true }
        assertEquals("§fVelkommen, Alice", alice.subtitle)
        assertEquals("§6Ravnborg", alice.sidebar?.title)
        assertEquals("§e> §fRavnborg §e<", alice.playerList?.header)
    }

    private fun request(zip: String, version: String = "1.20.4") = buildJsonObject {
        put("consent", true)
        put("mode", "fresh")
        put("archive", zip)
        put("version", version)
        put("tick", 22)
    }

    private fun archive(vararg entries: Pair<String, String>): String {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            for ((path, text) in entries) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(text.encodeToByteArray())
                zip.closeEntry()
            }
        }
        return Base64.getEncoder().encodeToString(bytes.toByteArray())
    }

    private fun JsonObject.client(name: String): Client {
        val client = Client(getValue("version").jsonPrimitive.content)
        for (value in getValue("packets").jsonArray) {
            val packet = value.jsonObject
            if (packet.getValue("recipient").jsonPrimitive.content != name) continue
            client.receive(Packet(
                packet.getValue("tick").jsonPrimitive.long, name, packet.getValue("id").jsonPrimitive.int,
                packet.getValue("payload").jsonPrimitive.content.hexToByteArray()
            ))
        }
        client.advanceTo(getValue("tick").jsonPrimitive.long)
        return client
    }
}
