package dev.tarkan.titlemanager.bukkit.runtime

import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer

// The plugin shades Adventure. Its default serializer silently reduces RGB
// to the legacy palette, even when the selected server supports true color.
val hudTextSerializer: LegacyComponentSerializer = LegacyComponentSerializer.builder()
    .hexColors()
    .useUnusualXRepeatedCharacterHexFormat()
    .build()
