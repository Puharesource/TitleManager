package dev.tarkan.titlemanager.simulation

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
        "1.8.8", "git-Spigot-e4d4710-e1ebe52", 47, "combined-json", "legacy-direct-nms-v1_8_R3",
        listOf("4502000000000000004600000000", "4500072248656c6c6f22", "4501022222")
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
