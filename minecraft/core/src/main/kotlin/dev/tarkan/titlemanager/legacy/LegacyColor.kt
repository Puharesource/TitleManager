package dev.tarkan.titlemanager.legacy

internal fun legacyRgb(red: Int, green: Int, blue: Int): String {
    require(red in 0..255 && green in 0..255 && blue in 0..255) { "RGB channels must be between 0 and 255" }
    return legacyRgb((red shl 16) or (green shl 8) or blue)
}

internal fun legacyRgb(rgb: Int): String = buildString(14) {
    append('§').append('x')
    for (shift in 20 downTo 0 step 4) {
        append('§').append("0123456789abcdef"[(rgb shr shift) and 15])
    }
}
