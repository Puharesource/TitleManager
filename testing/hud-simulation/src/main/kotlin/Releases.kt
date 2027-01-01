package dev.tarkan.titlemanager.simulation

/** A selector check is possible even for releases with no verified packet delivery. See MATRIX.md. */
data class Release(val version: String, val protocol: Int, val revision: String?) {
    val titleFormat = when {
        protocol < 315 -> "combined-json"
        protocol < 755 -> "combined-json-actionbar"
        protocol < 765 -> "split-json"
        else -> "split-nbt"
    }
    val direct: String? = when {
        revision == null -> null
        protocol <= 736 -> "legacy-direct-nms-$revision"
        protocol in 764..765 -> "nms-$revision"
        else -> null
    }
    val automatic: String = when {
        protocol >= 755 -> "bukkit-api"
        direct != null -> direct
        protocol >= 335 -> "legacy-spigot-api"
        else -> "legacy-spigot-title-api"
    }
}

// Use a null package for an unconfirmed revision or a modern API-only target.
// Each selector check supplies exactly these inputs, including the absent package.
val releases = buildList {
    fun group(protocol: Int, revision: String?, vararg versions: String) {
        for (version in versions) add(Release(version, protocol, revision))
    }

    group(47, "v1_8_R1", "1.8")
    group(47, null, "1.8.1", "1.8.2")
    group(47, "v1_8_R2", "1.8.3")
    group(47, "v1_8_R3", "1.8.4", "1.8.5", "1.8.6", "1.8.7", "1.8.8")
    group(47, null, "1.8.9")
    group(107, "v1_9_R1", "1.9")
    group(108, null, "1.9.1")
    group(109, "v1_9_R1", "1.9.2")
    group(110, null, "1.9.3")
    group(110, "v1_9_R2", "1.9.4")
    group(210, "v1_10_R1", "1.10")
    group(210, null, "1.10.1")
    group(210, "v1_10_R1", "1.10.2")
    group(315, "v1_11_R1", "1.11")
    group(316, null, "1.11.1")
    group(316, "v1_11_R1", "1.11.2")
    group(335, "v1_12_R1", "1.12")
    group(338, "v1_12_R1", "1.12.1")
    group(340, "v1_12_R1", "1.12.2")
    group(393, "v1_13_R1", "1.13")
    group(401, "v1_13_R2", "1.13.1")
    group(404, "v1_13_R2", "1.13.2")
    group(477, "v1_14_R1", "1.14")
    group(480, "v1_14_R1", "1.14.1")
    group(485, "v1_14_R1", "1.14.2")
    group(490, "v1_14_R1", "1.14.3")
    group(498, "v1_14_R1", "1.14.4")
    group(573, "v1_15_R1", "1.15")
    group(575, "v1_15_R1", "1.15.1")
    group(578, "v1_15_R1", "1.15.2")
    group(735, null, "1.16")
    group(736, "v1_16_R1", "1.16.1")
    group(751, "v1_16_R2", "1.16.2")
    group(753, "v1_16_R2", "1.16.3")
    group(754, "v1_16_R3", "1.16.4", "1.16.5")
    group(755, "v1_17_R1", "1.17")
    group(756, "v1_17_R1", "1.17.1")
    group(757, "v1_18_R1", "1.18", "1.18.1")
    group(758, "v1_18_R2", "1.18.2")
    group(759, "v1_19_R1", "1.19")
    group(760, "v1_19_R1", "1.19.1", "1.19.2")
    group(761, "v1_19_R2", "1.19.3")
    group(762, "v1_19_R3", "1.19.4")
    group(763, "v1_20_R1", "1.20", "1.20.1")
    group(764, "v1_20_R2", "1.20.2")
    group(765, "v1_20_R3", "1.20.3", "1.20.4")
    group(766, null, "1.20.5", "1.20.6")
    group(767, null, "1.21", "1.21.1")
    group(768, null, "1.21.2", "1.21.3")
    group(769, null, "1.21.4")
    group(770, null, "1.21.5")
    group(771, null, "1.21.6")
    group(772, null, "1.21.7", "1.21.8")
    group(773, null, "1.21.9", "1.21.10")
    group(774, null, "1.21.11")
    group(775, null, "26.1", "26.1.1", "26.1.2")
    group(776, null, "26.2")
    group(777, null, "26.3")
}
