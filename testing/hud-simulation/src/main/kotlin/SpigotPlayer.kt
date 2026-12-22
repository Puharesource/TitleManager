package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.Packet
import net.md_5.bungee.api.ChatMessageType
import net.md_5.bungee.api.chat.BaseComponent
import net.md_5.bungee.chat.ComponentSerializer
import org.bukkit.entity.Player
import org.mockbukkit.mockbukkit.ServerMock
import java.util.UUID

// Replay CraftPlayer's calls inside the isolated server loader. Its bundled
// CraftChatMessage and packet writers must use that server's own dependencies.
@Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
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
            } else {
                chat.getMethod("fromStringOrNull", String::class.java).invoke(null, value)
            }
            send(packet.getConstructor(action, nms("IChatBaseComponent")).newInstance(action.getField(mode).get(null), component))
        }
        send(packet.getConstructor(Int::class.java, Int::class.java, Int::class.java).newInstance(fadeIn, stay, fadeOut))
        if (title != null) text("TITLE", title)
        if (subtitle != null) text("SUBTITLE", subtitle)
    }

    override fun setPlayerListHeaderFooter(header: String?, footer: String?) {
        val packet = nms("PacketPlayOutPlayerListHeaderFooter").getConstructor().newInstance()
        fun component(value: String?) = chat.getMethod("fromStringOrNull", String::class.java, Boolean::class.java).invoke(null, value, true)
            ?: nms("ChatComponentText").getConstructor(String::class.java).newInstance("")
        packet.javaClass.getField("header").set(packet, component(header))
        packet.javaClass.getField("footer").set(packet, component(footer))
        send(packet)
    }

    override fun spigot(): Player.Spigot = object : Player.Spigot() {
        override fun sendMessage(vararg components: BaseComponent) {
            this@SpigotPlayer.sendMessage(spigotChat(loader, components))
        }

        // Older Spigot APIs expose locale on this wrapper.
        fun getLocale() = this@SpigotPlayer.locale().toString()

        override fun sendMessage(position: ChatMessageType, vararg message: BaseComponent) {
            require(position == ChatMessageType.ACTION_BAR)
            val packet = nms("PacketPlayOutChat")
            val channel = nms("ChatMessageType").getField("GAME_INFO").get(null)
            val components = packet.getField("components")
            val chatPacket = if (version.startsWith("1.16.")) {
                packet.getConstructor(nms("IChatBaseComponent"), channel.javaClass, UUID::class.java)
                    .newInstance(null, channel, UUID(0, 0))
            } else {
                packet.getConstructor(nms("IChatBaseComponent"), channel.javaClass).newInstance(null, channel)
            }
            // Cross the classloader boundary as JSON. CraftPlayer flattens
            // actionbars to one legacy text run through 1.15.
            val serializer = loader.loadClass("net.md_5.bungee.chat.ComponentSerializer")
            // The vararg serializer adds an empty parent for multiple runs.
            // That parent would turn into a spurious white prefix before 1.16.
            val json = message.joinToString(",", "[", "]") { ComponentSerializer.toString(it) }
            val runs = serializer.getMethod("parse", String::class.java).invoke(null, json)
            val text = loader.loadClass("net.md_5.bungee.api.chat.TextComponent")
            val content = if (version.startsWith("1.16.")) {
                runs
            } else {
                val legacy = components.type.componentType.getMethod("toLegacyText", components.type).invoke(null, runs)
                java.lang.reflect.Array.newInstance(text, 1).also {
                    java.lang.reflect.Array.set(it, 0, text.getConstructor(String::class.java).newInstance(legacy))
                }
            }
            components.set(chatPacket, content)
            send(chatPacket)
        }
    }
}

// Let the target Bungee serializer read and write the chat components before
// passing the received message to MockBukkit's chat inbox.
internal fun spigotChat(loader: ClassLoader, components: Array<out BaseComponent>): net.kyori.adventure.text.Component {
    val serializer = loader.loadClass("net.md_5.bungee.chat.ComponentSerializer")
    val runs = serializer.getMethod("parse", String::class.java).invoke(null, ComponentSerializer.toString(*components))
    val json = serializer.getMethod("toString", runs.javaClass).invoke(null, runs) as String
    return net.kyori.adventure.text.serializer.gson.GsonComponentSerializer.gson().deserialize(json)
}
