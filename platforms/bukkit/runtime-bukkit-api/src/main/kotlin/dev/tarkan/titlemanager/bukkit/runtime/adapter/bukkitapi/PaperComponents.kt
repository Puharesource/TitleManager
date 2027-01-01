package dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi

import dev.tarkan.titlemanager.bukkit.runtime.hudTextSerializer
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.ObjectComponent
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer
import org.bukkit.entity.Player
import org.bukkit.scoreboard.Objective
import org.bukkit.scoreboard.Team
import java.time.Duration

/** Immutable adapter conversions only. Each player keeps independent delivery state. */
internal class ConvertedFrames<T : Any> : LinkedHashMap<Component, T>(64, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Component, T>?) = size > 128
}

/** Resolve Paper's own Adventure types once. The packaged plugin relocates its
 * Adventure classes, so only JSON and JDK values may cross this boundary. */
class PaperComponents private constructor(private val player: Class<*>) {
    val type = player.getMethod("displayName").returnType
    val supportsObjects by lazy { type.methods.any { it.name == "object" && it.parameterCount == 1 } }
    val supportsShadows by lazy { type.methods.any { it.name == "shadowColor" && it.parameterCount == 0 } }
    private val adventure = type.packageName.removeSuffix(".text")
    fun adventureType(name: String): Class<*> = player.classLoader.loadClass("$adventure.$name")
    private val gson = adventureType("text.serializer.gson.GsonComponentSerializer")
    private val serializer = gson.getMethod("gson").invoke(null)
    private val deserialize = gson.getMethod("deserialize", Any::class.java)

    fun component(value: Component): Any = deserialize.invoke(serializer, GsonComponentSerializer.gson().serialize(value))

    private val title = adventureType("title.Title")
    private val times = adventureType("title.Title\$Times")
    private val duration = Duration::class.java
    private val createTimes = times.getMethod("times", duration, duration, duration)
    private val createTitle = title.getMethod("title", type, type, times)
    private val list = player.getMethod("sendPlayerListHeaderAndFooter", type, type)
    private val heading = Objective::class.java.getMethod("displayName", type)
    private val prefix = Team::class.java.getMethod("prefix", type)
    private val chat = player.getMethod("sendMessage", type)
    private val action = player.getMethod("sendActionBar", type)
    private val show = player.getMethod("showTitle", title)

    // A Sidebar is delivered on the server thread. Equal immutable frames share the
    // JSON round trip across viewers, while packet state stays with each scoreboard.
    private var converted: MutableMap<Component, Any>? = null

    private fun sidebarComponent(value: Component): Any {
        val frames = converted ?: ConvertedFrames<Any>().also { converted = it }
        return frames.getOrPut(value) {
            // CraftBukkit can deliver simple text directly. Keep long, interactive,
            // multiline and specially styled frames on the component transport.
            val compact = value.compact().withoutRootResets()
            val plain = if (compact.requiresComponent()) null else compact.toLegacyText()
            if (plain != null && plain.length <= 64 && '\n' !in plain && '\r' !in plain && '.' !in plain &&
                hudTextSerializer.deserialize(plain).compact() == compact
            ) {
                plain
            } else {
                component(value)
            }
        }
    }

    // A standalone coloured team prefix or heading has no parent decorations.
    // In a nested span a disabled decoration can cancel an inherited one.
    private fun Component.withoutRootResets(): Component {
        if (children().isNotEmpty() || color() == null) return this
        var root = this
        for (decoration in decorations) {
            if (this.decoration(decoration) == TextDecoration.State.FALSE) {
                root = root.decoration(decoration, TextDecoration.State.NOT_SET)
            }
        }
        return root
    }

    internal fun clearSidebarFrames() {
        converted = null
    }

    fun heading(objective: Objective, text: Component) {
        val frame = sidebarComponent(text)
        if (frame is String) objective.displayName = frame else heading.invoke(objective, frame)
    }

    fun prefix(team: Team, text: Component) {
        val frame = sidebarComponent(text)
        if (frame is String) team.setPrefix(frame) else prefix.invoke(team, frame)
    }

    fun playerList(player: Player, header: Component, footer: Component) {
        list.invoke(player, component(header), component(footer))
    }

    fun chat(player: Player, text: Component) {
        chat.invoke(player, component(text))
    }

    fun sendActionbar(player: Player, text: Component) {
        action.invoke(player, component(text))
    }

    fun showTitle(player: Player, top: Component, bottom: Component, fadeIn: Int, stay: Int, fadeOut: Int) {
        val timing = createTimes.invoke(null, Duration.ofMillis(50L * fadeIn), Duration.ofMillis(50L * stay), Duration.ofMillis(50L * fadeOut))
        show.invoke(player, createTitle.invoke(null, component(top), component(bottom), timing))
    }

    companion object {
        fun detect(loader: ClassLoader = Player::class.java.classLoader): PaperComponents? = try {
            // Exercise both class loaders at enable. Resolving methods alone leaves serializer
            // linkage failures and the cost of loading private Gson to the first joining player.
            val paper = PaperComponents(loader.loadClass("org.bukkit.entity.Player"))
            paper.takeIf { it.type.isInstance(it.component(Component.text("probe"))) }
        } catch (_: ReflectiveOperationException) {
            null
        } catch (_: LinkageError) {
            null
        }
    }
}

// Spigot can send components for Actionbar and chat even without Paper's Adventure API.
val spigotSupportsShadows by lazy {
    net.md_5.bungee.api.chat.BaseComponent::class.java.methods.any { it.name == "getShadowColorRaw" }
}

fun Component.hasFont(): Boolean = font() != null || children().any { it.hasFont() }

private val decorations = TextDecoration.values()

/** Legacy formatting cannot express a font, a shadow or explicitly disabled decoration. */
fun Component.requiresComponent(): Boolean = this is ObjectComponent || font() != null || shadowColor() != null ||
    decorations.any { decoration(it) == TextDecoration.State.FALSE } || children().any { it.requiresComponent() }
