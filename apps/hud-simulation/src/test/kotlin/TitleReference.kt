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
        "1.12.2", "git-Spigot-642f6d2-6103339", 340, "combined-json-actionbar", "legacy-direct-nms-v1_12_R1",
        listOf("4803000000000000004600000000", "4800267b226578747261223a5b7b2274657874223a2248656c6c6f227d5d2c2274657874223a22227d", "48010b7b2274657874223a22227d")
    ),
    TitleReference(
        "1.13", "git-Spigot-2b0e71c-4a24108", 393, "combined-json-actionbar", "legacy-direct-nms-v1_13_R1",
        listOf("4b03000000000000004600000000", "4b00267b226578747261223a5b7b2274657874223a2248656c6c6f227d5d2c2274657874223a22227d", "4b01046e756c6c")
    ),
    TitleReference(
        "1.13.2", "git-Spigot-f09662d-51d62de", 404, "combined-json-actionbar", "legacy-direct-nms-v1_13_R2",
        listOf("4b03000000000000004600000000", "4b00267b226578747261223a5b7b2274657874223a2248656c6c6f227d5d2c2274657874223a22227d", "4b01046e756c6c")
    ),
    TitleReference(
        "1.14.4", "git-Spigot-56f8471-6567017", 498, "combined-json-actionbar", "legacy-direct-nms-v1_14_R1",
        listOf("4f03000000000000004600000000", "4f00267b226578747261223a5b7b2274657874223a2248656c6c6f227d5d2c2274657874223a22227d", "4f01046e756c6c")
    ),
    TitleReference(
        "1.15.2", "git-Spigot-a99063f-ffc2b25", 578, "combined-json-actionbar", "legacy-direct-nms-v1_15_R1",
        listOf("5003000000000000004600000000", "5000267b226578747261223a5b7b2274657874223a2248656c6c6f227d5d2c2274657874223a22227d", "5001046e756c6c")
    ),
    TitleReference(
        "1.16.1", "git-Spigot-9639cf7-8fb6585", 736, "combined-json-actionbar", "legacy-direct-nms-v1_16_R1",
        listOf("4f03000000000000004600000000", "4f00267b226578747261223a5b7b2274657874223a2248656c6c6f227d5d2c2274657874223a22227d", "4f01046e756c6c")
    ),
    TitleReference(
        "1.16.3", "git-Spigot-57bbdd8-b8dd5ec", 753, "combined-json-actionbar", "legacy-spigot-api",
        listOf("4f03000000000000004600000000", "4f00267b226578747261223a5b7b2274657874223a2248656c6c6f227d5d2c2274657874223a22227d", "4f01046e756c6c")
    ),
    TitleReference(
        "1.16.5", "git-Spigot-9fb885e-296df56", 754, "combined-json-actionbar", "legacy-spigot-api",
        listOf("4f03000000000000004600000000", "4f00267b226578747261223a5b7b2274657874223a2248656c6c6f227d5d2c2274657874223a22227d", "4f01046e756c6c")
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
