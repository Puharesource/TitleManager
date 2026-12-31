package dev.tarkan.titlemanager.minecraft.authoring

import dev.tarkan.titlemanager.time.TitleManagerDuration

internal val defaultInterval = TitleManagerDuration.milliseconds(50)

internal fun Map<String, SourceValue>.updateInterval(): TitleManagerDuration? =
    durationSetting("updateInterval", positive = true) {
        long().also {
            if (it <= 0) fail("duration.invalid", "Update interval must be greater than zero milliseconds", "Use a whole number above zero")
        }
    }

internal fun Map<String, SourceValue>.durationSetting(
    key: String,
    positive: Boolean,
    milliseconds: SourceValue.() -> Long,
): TitleManagerDuration? {
    checkDurationKeys(key)
    return this[key]?.duration(positive) ?: this["${key}Milliseconds"]?.let { TitleManagerDuration.milliseconds(it.milliseconds()) }
}

internal fun Map<String, SourceValue>.checkDurationKeys(key: String) {
    val old = "${key}Milliseconds"
    val value = this[key]
    if (value != null && old in this) {
        val message = "Choose either $key or $old"
        value.fail("settings.conflict", message, message)
    }
}
