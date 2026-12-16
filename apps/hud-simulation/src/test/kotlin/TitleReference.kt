package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.Packet
import kotlin.test.assertEquals

// Independent server writer probes. See REFERENCES.md for inputs and reproduction.
data class TitleReference(
    val version: String,
    val build: String,
    val protocol: Int,
    val format: String,
    val adapter: String,
    val packets: List<String>
)

val helloReferences = listOf(
    TitleReference(
        "1.8", "git-Spigot-c3c767f-33d5de3", 47, "combined-json", "legacy-direct-nms-v1_8_R1",
        listOf("4502000000000000004600000000", "4500072248656c6c6f22", "4501022222")
    ),
    TitleReference(
        "1.8.3", "git-Spigot-870264a-0a645a2", 47, "combined-json", "legacy-direct-nms-v1_8_R2",
        listOf("4502000000000000004600000000", "4500072248656c6c6f22", "4501022222")
    ),
    TitleReference(
        "1.8.8", "git-Spigot-e4d4710-e1ebe52", 47, "combined-json", "legacy-direct-nms-v1_8_R3",
        listOf("4502000000000000004600000000", "4500072248656c6c6f22", "4501022222")
    ),
    TitleReference(
        "1.9", "git-Spigot-d20369f-7fc5cd8", 107, "combined-json", "legacy-direct-nms-v1_9_R1",
        listOf("4502000000000000004600000000", "4500107b2274657874223a2248656c6c6f227d", "45010b7b2274657874223a22227d")
    ),
    TitleReference(
        "1.9.4", "git-Spigot-798f32d-0cd0397", 110, "combined-json", "legacy-direct-nms-v1_9_R2",
        listOf("4502000000000000004600000000", "4500107b2274657874223a2248656c6c6f227d", "45010b7b2274657874223a22227d")
    ),
    TitleReference(
        "1.10.2", "git-Spigot-850da7e-b5fb9a1", 210, "combined-json", "legacy-direct-nms-v1_10_R1",
        listOf("4502000000000000004600000000", "4500107b2274657874223a2248656c6c6f227d", "45010b7b2274657874223a22227d")
    ),
    TitleReference(
        "1.11.2", "git-Spigot-3fb9445-fbb47e8", 316, "combined-json-actionbar", "legacy-direct-nms-v1_11_R1",
        listOf("4503000000000000004600000000", "4500107b2274657874223a2248656c6c6f227d", "45010b7b2274657874223a22227d")
    ),
    TitleReference(
        "1.20.4", "git-Paper-499", 765, "split-nbt", "bukkit-api",
        listOf("64000000000000004600000000", "630a09000565787472610800000001000548656c6c6f08000474657874000000", "61080000")
    ),
    TitleReference(
        "1.20.4", "git-Paper-499", 765, "split-nbt", "nms-v1_20_R3",
        listOf("64000000000000004600000000", "6308000548656c6c6f", "61080000")
    )
)

fun Trace.assertHello(references: List<TitleReference> = helloReferences) {
    val context = "$version ($adapter) showTitle(Hello) tick $tick"
    val reference = references.singleOrNull { it.version == version && it.adapter == adapter }
        ?: throw AssertionError("$context missing reference or duplicate")
    val release = titleTarget(version).release
    assertEquals(reference.build, System.getProperty("hud.build.$version"), context)
    assertEquals(reference.protocol, release.protocol, context)
    assertEquals(reference.format, release.titleFormat, context)
    val expected = reference.packets.map { hex ->
        Packet(1, "Alice", hex.take(2).toInt(16), hex.drop(2).hexToByteArray())
    }
    try {
        assertMatches(Trace(version, adapter, expected, 1))
    } catch (failure: AssertionError) {
        throw AssertionError("showTitle(Hello) ${failure.message}", failure)
    }
    val client = client("Alice")
    assertEquals("Hello", client.title, context)
    assertEquals("", client.subtitle, context)
    assertEquals(1.0, client.opacity, context)
    client.advanceTo(70)
    assertEquals("Hello", client.title, "$version ($adapter) showTitle(Hello) tick 70")
    client.advanceTo(71)
    assertEquals(null, client.title, "$version ($adapter) showTitle(Hello) tick 71")
}
