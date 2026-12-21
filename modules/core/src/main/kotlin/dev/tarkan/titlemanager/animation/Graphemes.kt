package dev.tarkan.titlemanager.animation

/** Exclusive UTF-16 offsets of complete, visible characters, including combining sequences. */
fun graphemeEnds(text: String): List<Int> = dev.tarkan.titlemanager.engine.text.graphemeEnds(text)
