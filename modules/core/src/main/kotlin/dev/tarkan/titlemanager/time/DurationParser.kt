package dev.tarkan.titlemanager.time

import dev.tarkan.titlemanager.minecraft.expressions.MinecraftDuration

internal fun parseDuration(input: String): TitleManagerDuration {
    val parsed = MinecraftDuration.parse(input)
    return when (parsed.clock) {
        MinecraftDuration.Clock.TICKS -> TitleManagerDuration.ticks(parsed.quantity)
        MinecraftDuration.Clock.ELAPSED -> TitleManagerDuration.milliseconds(parsed.quantity)
    }
}
