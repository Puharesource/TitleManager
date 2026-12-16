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

// Shared CraftPlayer conversion build. IDs come from independent protocol probes.
private fun nbtTitle(version: String, protocol: Int, times: String, title: String, subtitle: String) =
    TitleReference(version, "git-Paper-499", protocol, "split-nbt", "bukkit-api", listOf(
        times + "000000000000004600000000",
        title + "0a09000565787472610800000001000548656c6c6f08000474657874000000",
        subtitle + "080000"
    ))

private fun jsonTitle(version: String, protocol: Int): TitleReference {
    val capture = checkNotNull(TitleReference::class.java.getResource("/modern/$version.hex")).readText().lines()
    return TitleReference(version, "git-Paper-318", protocol, "split-json", "bukkit-api", capture.slice(1..3))
}

val helloReferences = listOf(
    jsonTitle("1.18.2", 758),
    jsonTitle("1.19", 759),
    jsonTitle("1.19.2", 760),
    jsonTitle("1.19.3", 761),
    jsonTitle("1.20.1", 763),
    nbtTitle("1.21.1", 767, "66", "65", "63"),
    nbtTitle("1.21.3", 768, "6d", "6c", "6a"),
    nbtTitle("1.21.4", 769, "6d", "6c", "6a"),
    nbtTitle("1.21.5", 770, "6c", "6b", "69"),
    nbtTitle("1.21.11", 774, "71", "70", "6e"),
    nbtTitle("26.1.2", 775, "73", "72", "70"),
    nbtTitle("26.2", 776, "73", "72", "70"),
    nbtTitle("26.3", 777, "75", "74", "72"),
    TitleReference(
        "1.17.1", "3171-Spigot-610a8c0-fb556bf", 756, "split-json", "bukkit-api",
        listOf("5a000000000000004600000000", "59267b226578747261223a5b7b2274657874223a2248656c6c6f227d5d2c2274657874223a22227d", "57046e756c6c")
    ),
    TitleReference(
        "1.20.2", "git-Paper-318", 764, "split-json", "bukkit-api",
        listOf("62000000000000004600000000", "61267b226578747261223a5b7b2274657874223a2248656c6c6f227d5d2c2274657874223a22227d", "5f0b7b2274657874223a22227d")
    ),
    TitleReference(
        "1.20.2", "git-Paper-318", 764, "split-json", "nms-v1_20_R2",
        listOf("62000000000000004600000000", "61107b2274657874223a2248656c6c6f227d", "5f0b7b2274657874223a22227d")
    ),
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
    val writerVersion = when {
        release.protocol > 765 -> "1.20.4"
        release.protocol in 757..764 -> "1.20.2"
        else -> version
    }
    assertEquals(reference.build, System.getProperty("hud.build.$writerVersion"), context)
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
