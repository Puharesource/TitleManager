package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.paperProtocols
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer
import org.bukkit.boss.BarColor
import org.bukkit.boss.BarFlag
import org.bukkit.boss.BarStyle
import org.bukkit.boss.BossBar
import org.bukkit.craftbukkit.v1_17_R1.Spigot17Runtime
import org.bukkit.craftbukkit.v1_20_R3.JsonPaperRuntime
import org.bukkit.craftbukkit.v1_20_R3.PaperRuntime
import org.bukkit.entity.Player
import java.util.function.BiConsumer
import net.kyori.adventure.bossbar.BossBar as AdventureBar

// CraftBossBar and the packet writer live in the target loader. Substitute only
// the list of connected players and the connection's packet dispatch.
internal class DeliveryBossBar(
    version: String,
    title: String,
    color: BarColor,
    style: BarStyle,
    flags: Array<out BarFlag>,
) : BossBar,
    AdventureBar.Listener {
    private val wire = paperProtocols[version]
    private val paper = when (wire?.writerVersion) {
        "1.20.2" -> JsonPaperRuntime
        "1.20.4" -> PaperRuntime
        else -> null
    }
    private val loader = paper?.serialize?.declaringClass?.classLoader ?: Spigot17Runtime.loader
    private val revision = releases.single { it.version == (wire?.writerVersion ?: version) }.revision
    private val type = loader.loadClass("org.bukkit.craftbukkit.$revision.boss.CraftBossBar")
    private val packets = loader.loadClass(
        "net.minecraft.network.protocol.game." +
            if (paper == null) "PacketPlayOutBoss" else "ClientboundBossEventPacket",
    )
    private fun native(value: Enum<*>) = loader.loadClass(value.javaClass.name).getField(value.name).get(null)
    private val craft = type.constructors.single { it.parameterCount == 4 }.newInstance(
        title,
        native(color),
        native(style),
        java.lang.reflect.Array.newInstance(loader.loadClass("org.bukkit.boss.BarFlag"), flags.size).also { array ->
            flags.forEachIndexed { index, flag -> java.lang.reflect.Array.set(array, index, native(flag)) }
        },
    )
    private val handle = type.getMethod("getHandle").invoke(craft)
    private val viewers = linkedSetOf<SimulatedPlayer>()

    private fun send(action: String, recipients: Collection<SimulatedPlayer> = viewers) {
        if (recipients.isEmpty()) return
        val input = if (action == "Remove") handle.javaClass.getMethod(if (paper == null) "i" else "getId").invoke(handle) else handle
        val packet = packets.methods.single { it.name == "create${action}Packet" }.invoke(null, input)
        val output = BiConsumer<Int, ByteArray> { id, bytes ->
            recipients.forEach { it.deliverBossBar(wire?.bossBar ?: id, bytes) }
        }
        if (paper == null) {
            Spigot17Runtime.send.invoke(Spigot17Runtime.bridge(output), packet)
        } else {
            paper.serialize.invoke(null, packet, output)
        }
    }

    private fun change(method: String, value: Any, action: String) {
        type.methods.single { it.name == method && it.parameterCount == 1 }.invoke(craft, value)
        if (isVisible) send(action)
    }

    companion object {
        private fun AdventureBar.Overlay.style() = BarStyle.valueOf(name.replace("PROGRESS", "SOLID").replace("NOTCHED", "SEGMENTED"))
        private fun AdventureBar.Flag.flag() = BarFlag.valueOf(name.replace("DARKEN_SCREEN", "DARKEN_SKY").replace("CREATE_WORLD_FOG", "CREATE_FOG"))
        fun from(version: String, bar: AdventureBar) = DeliveryBossBar(
            version,
            "",
            BarColor.valueOf(bar.color().name),
            bar.overlay().style(),
            bar.flags().map { it.flag() }.toTypedArray(),
        ).apply {
            progress = bar.progress().toDouble()
            setName(bar.name())
        }
    }

    private fun setName(text: Component) {
        val component = requireNotNull(paper).rich.invoke(null, GsonComponentSerializer.gson().serialize(text.forPaperWriter()))
        handle.javaClass.getMethod("setName", loader.loadClass("net.minecraft.network.chat.Component")).invoke(handle, component)
        send("UpdateName")
    }

    override fun bossBarNameChanged(bar: AdventureBar, oldName: Component, newName: Component) = setName(newName)
    override fun bossBarProgressChanged(bar: AdventureBar, oldProgress: Float, newProgress: Float) = setProgress(newProgress.toDouble())
    override fun bossBarColorChanged(bar: AdventureBar, oldColor: AdventureBar.Color, newColor: AdventureBar.Color) = setColor(BarColor.valueOf(newColor.name))
    override fun bossBarOverlayChanged(bar: AdventureBar, oldOverlay: AdventureBar.Overlay, newOverlay: AdventureBar.Overlay) = setStyle(newOverlay.style())
    override fun bossBarFlagsChanged(bar: AdventureBar, added: Set<AdventureBar.Flag>, removed: Set<AdventureBar.Flag>) {
        added.forEach { addFlag(it.flag()) }
        removed.forEach { removeFlag(it.flag()) }
    }

    override fun addPlayer(player: Player) {
        if (viewers.add(player as SimulatedPlayer) && isVisible) send("Add", listOf(player))
    }

    override fun removePlayer(player: Player) {
        if (viewers.remove(player as SimulatedPlayer) && isVisible) send("Remove", listOf(player))
    }

    override fun getPlayers(): List<Player> = viewers.toList()
    override fun removeAll() = players.forEach(::removePlayer)
    override fun getTitle() = type.getMethod("getTitle").invoke(craft) as String
    override fun setTitle(title: String?) = change("setTitle", title.orEmpty(), "UpdateName")
    override fun getStyle() = BarStyle.valueOf(type.getMethod("getStyle").invoke(craft).toString())
    override fun setStyle(style: BarStyle) = change("setStyle", native(style), "UpdateStyle")
    override fun getColor() = BarColor.valueOf(type.getMethod("getColor").invoke(craft).toString())
    override fun setColor(color: BarColor) = change("setColor", native(color), "UpdateStyle")
    override fun getProgress() = type.getMethod("getProgress").invoke(craft) as Double
    override fun setProgress(progress: Double) = change("setProgress", progress, "UpdateProgress")
    override fun hasFlag(flag: BarFlag) = type.getMethod("hasFlag", native(flag).javaClass).invoke(craft, native(flag)) as Boolean
    override fun addFlag(flag: BarFlag) = change("addFlag", native(flag), "UpdateProperties")
    override fun removeFlag(flag: BarFlag) = change("removeFlag", native(flag), "UpdateProperties")
    override fun isVisible() = type.getMethod("isVisible").invoke(craft) as Boolean
    override fun setVisible(visible: Boolean) {
        if (isVisible == visible) return
        type.getMethod("setVisible", Boolean::class.java).invoke(craft, visible)
        send(if (visible) "Add" else "Remove")
    }
    override fun show() = setVisible(true)
    override fun hide() = setVisible(false)
}
