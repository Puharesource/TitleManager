package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.Packet
import java.io.File
import java.net.URLClassLoader

abstract class SpigotServer : SimulatedServer() {
    abstract fun player(name: String, send: (Packet) -> Unit): SimulatedPlayer
}

// Initializing PLAY instantiates unrelated packets, including inventory types
// that depend on the target Bukkit API. Resolve IDs in the complete server jar.
private val loaders = mutableMapOf<String, ClassLoader>()
internal fun spigot(version: String) = loaders.getOrPut(version) {
    val file = File(System.getProperty("hud.spigot.$version"))
    URLClassLoader(arrayOf(file.toURI().toURL()), ClassLoader.getPlatformClassLoader())
}

private val packetIds = mutableMapOf<Class<*>, Int>()

internal fun spigotId(type: Class<*>): Int = packetIds.getOrPut(type) {
    fun nms(name: String) = type.classLoader.loadClass("${type.packageName}.$name")
    val direction = nms("EnumProtocolDirection")
    val protocol = nms("EnumProtocol")
    protocol.getMethod("a", direction, nms("Packet"))
        .invoke(protocol.getField("PLAY").get(null), direction.getField("CLIENTBOUND").get(null),
            type.getConstructor().newInstance()) as Int
}
