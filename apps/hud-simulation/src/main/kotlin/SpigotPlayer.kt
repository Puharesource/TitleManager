package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.Packet
import org.mockbukkit.mockbukkit.ServerMock

// Replay CraftPlayer's calls inside the isolated server loader. Its bundled
// CraftChatMessage and packet writers must use that server's own dependencies.
open class SpigotPlayer(server: ServerMock, name: String, send: (Packet) -> Unit) : SimulatedPlayer(server, name, send) {
    private val version = server.bukkitVersion.substringBefore('-')
    private val revision = server.javaClass.packageName.substringAfterLast('.')
    private val loader get() = spigot(version)
    private fun nms(type: String) = loader.loadClass("net.minecraft.server.$revision.$type")
    private val chat get() = loader.loadClass("org.bukkit.craftbukkit.$revision.util.CraftChatMessage")

    private fun send(packet: Any) = sendSpigot(packet) { id, payload ->
        deliver(Packet(server.scheduler.currentTick, name, id, payload))
    }

    override fun sendTitle(title: String?, subtitle: String?, fadeIn: Int, stay: Int, fadeOut: Int) {
        val packet = nms("PacketPlayOutTitle")
        val action = nms("PacketPlayOutTitle\$EnumTitleAction")
        fun text(mode: String, value: String) {
            val component = if (version == "1.12.2") {
                (chat.getMethod("fromString", String::class.java).invoke(null, value) as Array<*>).first()
            } else chat.getMethod("fromStringOrNull", String::class.java).invoke(null, value)
            send(packet.getConstructor(action, nms("IChatBaseComponent")).newInstance(action.getField(mode).get(null), component))
        }
        send(packet.getConstructor(Int::class.java, Int::class.java, Int::class.java).newInstance(fadeIn, stay, fadeOut))
        if (title != null) text("TITLE", title)
        if (subtitle != null) text("SUBTITLE", subtitle)
    }
}
