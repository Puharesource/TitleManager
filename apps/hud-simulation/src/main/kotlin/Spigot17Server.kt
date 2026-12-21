// The adapter expects this exact versioned CraftBukkit package.
@file:Suppress("DEPRECATION", "ktlint:standard:package-name")

package org.bukkit.craftbukkit.v1_17_R1

import dev.tarkan.titlemanager.hud.Packet
import dev.tarkan.titlemanager.simulation.PlayerInfo
import dev.tarkan.titlemanager.simulation.SimulatedPlayer
import dev.tarkan.titlemanager.simulation.SimulatedServer
import net.md_5.bungee.api.ChatMessageType
import net.md_5.bungee.api.chat.BaseComponent
import net.md_5.bungee.chat.ComponentSerializer
import org.bukkit.entity.Player
import dev.tarkan.titlemanager.simulation.spigotChat
import java.io.File
import java.net.URLClassLoader
import java.util.function.BiConsumer

class Spigot17Server : SimulatedServer() {
    override fun getBukkitVersion() = "1.17.1-R0.1-SNAPSHOT"
}

internal object Spigot17Runtime {
    val loader = URLClassLoader(
        listOf("hud.spigot17.bridge", "hud.spigot.1.17.1").flatMap { System.getProperty(it).split(File.pathSeparator) }
            .map { File(it).toURI().toURL() }.toTypedArray(),
        ClassLoader.getPlatformClassLoader()
    )
    private val type = loader.loadClass("dev.tarkan.titlemanager.simulation.Spigot17")
    fun bridge(output: BiConsumer<Int, ByteArray>) = type.constructors.single().newInstance(output)
    val actionbar = type.methods.single { it.name == "actionbar" }
    private val info = type.methods.single { it.name == "playerInfo" }
    fun playerInfo(bridge: Any, action: PlayerInfo, subject: SimulatedPlayer) {
        val mode = when (action) {
            PlayerInfo.ADD -> 0
            PlayerInfo.LATENCY -> 2
            PlayerInfo.REMOVE -> 4
        }
        info.invoke(bridge, mode, subject.uniqueId, subject.name, subject.ping)
    }
    val header = type.methods.single { it.name == "headerFooter" }
    val team = type.methods.single { it.name == "team" }
    val send = type.methods.single { it.name == "send" }
    val title = type.methods.single { it.name == "title" }
}

internal class Spigot17Player(server: SimulatedServer, name: String, send: (Packet) -> Unit) :
    SimulatedPlayer(server, name, send) {
    private val bridge = Spigot17Runtime.bridge { id, bytes -> deliver(Packet(server.scheduler.currentTick, name, id, bytes)) }

    // Player.sendActionBar(String) is a Paper extension missing from this server API.
    override fun sendActionBar(message: String): Unit = throw NoSuchMethodError("Player.sendActionBar(String)")

    override fun spigot(): Player.Spigot = object : Player.Spigot() {
        override fun sendMessage(vararg components: BaseComponent) {
            this@Spigot17Player.sendMessage(spigotChat(Spigot17Runtime.loader, components))
        }

        override fun sendMessage(position: ChatMessageType, vararg components: BaseComponent) {
            require(position == ChatMessageType.ACTION_BAR)
            Spigot17Runtime.actionbar.invoke(bridge, ComponentSerializer.toString(*components))
        }
    }

    internal override fun playerInfo(action: PlayerInfo, subject: SimulatedPlayer) {
        Spigot17Runtime.playerInfo(bridge, action, subject)
    }

    override fun setPlayerListHeaderFooter(header: String?, footer: String?) {
        Spigot17Runtime.header.invoke(bridge, header, footer)
    }

    override fun sendTitle(title: String?, subtitle: String?, fadeIn: Int, stay: Int, fadeOut: Int) {
        Spigot17Runtime.title.invoke(bridge, title, subtitle, fadeIn, stay, fadeOut)
    }
}
