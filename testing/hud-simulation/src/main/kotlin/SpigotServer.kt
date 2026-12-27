package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.Packet
import org.bukkit.boss.BarColor
import org.bukkit.boss.BarFlag
import org.bukkit.boss.BarStyle
import org.bukkit.boss.BossBar
import java.io.File
import java.net.URLClassLoader
import java.util.function.BiConsumer

abstract class SpigotServer : SimulatedServer() {
    override fun createBossBar(title: String?, color: BarColor, style: BarStyle, vararg flags: BarFlag): BossBar {
        val craft = Class.forName("${javaClass.packageName}.boss.CraftBossBar")
        return craft.getConstructor(String::class.java, BarColor::class.java, BarStyle::class.java, Array<BarFlag>::class.java)
            .newInstance(title, color, style, flags) as BossBar
    }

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
        .invoke(
            protocol.getField("PLAY").get(null),
            direction.getField("CLIENTBOUND").get(null),
            type.getConstructor().newInstance(),
        ) as Int
}

internal fun sendSpigot(packet: Any, output: BiConsumer<Int, ByteArray>) {
    val loader = packet.javaClass.classLoader
    val id = spigotId(packet.javaClass)
    val buffer = loader.loadClass("io.netty.buffer.Unpooled").getMethod("buffer").invoke(null)
    val serializer = loader.loadClass("${packet.javaClass.packageName}.PacketDataSerializer")
    try {
        val data = serializer.getConstructor(loader.loadClass("io.netty.buffer.ByteBuf")).newInstance(buffer)
        packet.javaClass.getMethod("b", serializer).invoke(packet, data)
        val bytes = ByteArray(buffer.javaClass.getMethod("readableBytes").invoke(buffer) as Int)
        buffer.javaClass.getMethod("readBytes", ByteArray::class.java).invoke(buffer, bytes)
        output.accept(id, bytes)
    } finally {
        buffer.javaClass.getMethod("release").invoke(buffer)
    }
}
