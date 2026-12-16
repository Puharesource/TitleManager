package org.bukkit.craftbukkit.v1_20_R3

import dev.tarkan.titlemanager.hud.Packet
import dev.tarkan.titlemanager.simulation.SimulatedServer
import org.mockbukkit.mockbukkit.ServerMock
import org.mockbukkit.mockbukkit.entity.PlayerMock
import java.io.File
import java.net.URLClassLoader
import java.util.function.BiConsumer

class ModernServer : SimulatedServer() {
    override fun getBukkitVersion() = "1.20.4-R0.1-SNAPSHOT"
}

class ModernPlayer(private val simulation: ServerMock, name: String, private val deliver: (Packet) -> Unit) : PlayerMock(simulation, name, java.util.UUID.nameUUIDFromBytes("OfflinePlayer:$name".toByteArray())) {
    override fun sendTitle(title: String?, subtitle: String?, fadeIn: Int, stay: Int, fadeOut: Int) {
        convert.invoke(null, title, subtitle, fadeIn, stay, fadeOut, BiConsumer<Int, ByteArray> { id, payload ->
            deliver(Packet(simulation.scheduler.currentTick, name, id, payload))
        })
    }

    companion object {
        private val convert by lazy {
            val urls = System.getProperty("hud.paper").split(File.pathSeparator).map { File(it).toURI().toURL() }
            val loader = URLClassLoader(urls.toTypedArray(), ClassLoader.getPlatformClassLoader())
            loader.loadClass("dev.tarkan.titlemanager.simulation.Paper").methods.single { it.name == "sendTitle" }
        }
    }
}
