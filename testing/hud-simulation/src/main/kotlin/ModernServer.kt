// The adapter expects this exact versioned CraftBukkit package.
@file:Suppress("ktlint:standard:package-name")

package org.bukkit.craftbukkit.v1_20_R3

import dev.tarkan.titlemanager.hud.Packet
import dev.tarkan.titlemanager.hud.paperProtocols
import dev.tarkan.titlemanager.simulation.DeliveryBossBar
import dev.tarkan.titlemanager.simulation.PlayerInfo
import dev.tarkan.titlemanager.simulation.SimulatedPlayer
import dev.tarkan.titlemanager.simulation.SimulatedServer
import dev.tarkan.titlemanager.simulation.forPaperWriter
import dev.tarkan.titlemanager.simulation.playerWriter
import dev.tarkan.titlemanager.simulation.titleTarget
import net.kyori.adventure.bossbar.BossBar
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer
import net.kyori.adventure.title.Title
import org.bukkit.craftbukkit.v1_17_R1.Spigot17Runtime
import org.mockbukkit.mockbukkit.ServerMock
import java.io.File
import java.net.URLClassLoader

class ModernServer : SimulatedServer() {
    override fun getBukkitVersion() = "1.20.4-R0.1-SNAPSHOT"
}

open class ModernPlayer(private val simulation: ServerMock, name: String, send: (Packet) -> Unit) : SimulatedPlayer(simulation, name, send) {
    private val version = simulation.bukkitVersion.substringBefore('-')
    private val wire = paperProtocols.getValue(version)
    private val runtime = if (wire.nbt) PaperRuntime else JsonPaperRuntime

    override fun getProtocolVersion() = titleTarget(version).release.protocol

    private val bars = mutableMapOf<BossBar, DeliveryBossBar>()

    override fun showBossBar(bar: BossBar) {
        val native = DeliveryBossBar.from(version, bar)
        bars[bar] = native
        bar.addListener(native)
        native.addPlayer(this)
    }

    override fun hideBossBar(bar: BossBar) {
        val native = bars.remove(bar) ?: return
        bar.removeListener(native)
        native.removePlayer(this)
    }

    override fun showTitle(title: Title) {
        val times = requireNotNull(title.times())
        val gson = GsonComponentSerializer.gson()
        runtime.richTitle.invoke(
            null,
            gson.serialize(title.title().forPaperWriter()),
            gson.serialize(title.subtitle().forPaperWriter()),
            (times.fadeIn().toMillis() / 50).toInt(),
            (times.stay().toMillis() / 50).toInt(),
            (times.fadeOut().toMillis() / 50).toInt(),
            receiver,
        )
    }

    override fun sendTitle(title: String?, subtitle: String?, fadeIn: Int, stay: Int, fadeOut: Int) {
        runtime.convert.invoke(null, title, subtitle, fadeIn, stay, fadeOut, receiver)
    }

    internal override fun playerInfo(action: PlayerInfo, subject: SimulatedPlayer) {
        if (wire.rosterFlags == 0) {
            // Before 1.19.3 the action also encoded removal. 1.19 adds an optional profile key.
            val bridge = Spigot17Runtime.bridge { _, payload ->
                val bytes = if (version != "1.18.2" && action == PlayerInfo.ADD) payload + 0.toByte() else payload
                deliver(Packet(simulation.scheduler.currentTick, name, wire.info, bytes))
            }
            Spigot17Runtime.playerInfo(bridge, action, subject)
        } else {
            runtime.info.invoke(null, action.name, subject.uniqueId, subject.name, subject.ping, receiver)
        }
    }

    override fun setPlayerListHeaderFooter(header: String?, footer: String?) {
        runtime.headerFooter.invoke(null, header, footer, receiver)
    }

    override fun sendPlayerListHeaderAndFooter(header: Component, footer: Component) {
        val gson = GsonComponentSerializer.gson()
        runtime.richList.invoke(null, gson.serialize(header.forPaperWriter()), gson.serialize(footer.forPaperWriter()), receiver)
    }

    override fun sendActionBar(message: Component) {
        runtime.richActionbar.invoke(null, GsonComponentSerializer.gson().serialize(message.forPaperWriter()), receiver)
    }

    override fun sendActionBar(message: String) {
        runtime.actionbar.invoke(null, message, receiver)
    }

    protected fun sendDirect(packet: Any) {
        runtime.serialize.invoke(null, packet, receiver)
    }

    private val receiver = playerWriter(version) { id, payload ->
        deliver(Packet(simulation.scheduler.currentTick, name, id, payload))
    }
}

internal object PaperRuntime : PaperBridge("hud.paper", "v1_20_R3") {
    val scoreWriter = serialize.declaringClass.classLoader.loadClass("dev.tarkan.titlemanager.simulation.v1p20r3.ScoreWriter")
        .methods.single { it.name == "packet" }
    val teamWriter = serialize.declaringClass.classLoader.loadClass("dev.tarkan.titlemanager.simulation.v1p20r3.TeamWriter")
        .methods.single { it.name == "write" }
}
internal object JsonPaperRuntime : PaperBridge("hud.paperJson", "v1_20_R2")

internal open class PaperBridge(property: String, revision: String) {
    val playerClass = "org.bukkit.craftbukkit.$revision.entity.CraftPlayer"
    private val paper = URLClassLoader(
        System.getProperty(property).split(File.pathSeparator).map { File(it).toURI().toURL() }.toTypedArray(),
        ClassLoader.getPlatformClassLoader(),
    )
    private val adapterPackage = revision.replace("_R", "r").replace('_', 'p')
    private val bridge = Class.forName("dev.tarkan.titlemanager.simulation.$adapterPackage.Paper", true, paper)
    val headerFooter = bridge.methods.single { it.name == "headerFooter" }
    val info = bridge.methods.single { it.name == "playerInfo" }
    val richActionbar = bridge.methods.single { it.name == "richActionbar" }
    val richList = bridge.methods.single { it.name == "richList" }
    val rich = bridge.methods.single { it.name == "rich" }
    val richTitle = bridge.methods.single { it.name == "richTitle" }
    val convert = bridge.methods.single { it.name == "sendTitle" }
    val actionbar = bridge.methods.single { it.name == "sendActionBar" }
    val serialize = bridge.methods.single { it.name == "send" }

    // Only the direct module and connection fixtures link against the target's packet classes.
    // The rest of the plugin keeps MockBukkit's Bukkit and Adventure types.
    val direct = object : ClassLoader(ModernPlayer::class.java.classLoader) {
        override fun loadClass(name: String): Class<*> {
            findLoadedClass(name)?.let { return it }
            return when {
                name.startsWith("dev.tarkan.titlemanager.nms.direct.$adapterPackage.") ||
                    name == playerClass ||
                    name == "net.minecraft.server.level.ServerPlayer" ||
                    name == "net.minecraft.server.network.ServerGamePacketListenerImpl" -> {
                    val bytes = parent.getResourceAsStream(name.replace('.', '/') + ".class")!!.use { it.readBytes() }
                    defineClass(name, bytes, 0, bytes.size)
                }

                name.startsWith("net.minecraft.") ||
                    name == "org.bukkit.craftbukkit.$revision.util.CraftChatMessage" -> paper.loadClass(name)

                else -> super.loadClass(name)
            }
        }
    }
}

internal fun directPaper(adapter: String?) = when (adapter) {
    "nms-v1_20_R2" -> JsonPaperRuntime
    "nms-v1_20_R3" -> PaperRuntime
    else -> null
}

fun modernPlayer(server: SimulatedServer, name: String, deliver: (Packet) -> Unit): ModernPlayer {
    val paper = directPaper(server.adapter) ?: return ModernPlayer(server, name, deliver)
    return paper.direct.loadClass(paper.playerClass)
        .constructors.single().newInstance(server, name, deliver) as ModernPlayer
}
