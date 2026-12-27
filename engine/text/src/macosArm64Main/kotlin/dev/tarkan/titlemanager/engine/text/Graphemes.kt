package dev.tarkan.titlemanager.engine.text

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSMaxRange
import platform.Foundation.NSString
import platform.Foundation.create
import platform.Foundation.rangeOfComposedCharacterSequenceAtIndex

@OptIn(BetaInteropApi::class, ExperimentalForeignApi::class)
actual fun graphemeEnds(text: String): List<Int> = buildList {
    val value = NSString.create(string = text)
    var offset = 0
    while (offset < text.length) {
        offset = NSMaxRange(value.rangeOfComposedCharacterSequenceAtIndex(offset.toULong())).toInt()
        add(offset)
    }
}
