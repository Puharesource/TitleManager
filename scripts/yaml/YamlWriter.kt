package dev.tarkan.titlemanager.probe

import it.krzeminski.snakeyaml.engine.kmp.api.StreamDataWriter

class YamlWriter : StreamDataWriter {
    private val output = StringBuilder()

    override fun write(str: String) {
        output.append(str)
    }

    override fun write(str: String, off: Int, len: Int) {
        output.append(str, off, off + len)
    }

    override fun toString() = output.toString()
}
