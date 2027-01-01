import dev.tarkan.titlemanager.bukkit.api.HudText
import dev.tarkan.titlemanager.bukkit.api.Sidebar
import dev.tarkan.titlemanager.bukkit.api.sidebar
import dev.tarkan.titlemanager.text.richText
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer
import org.bukkit.Server
import org.bukkit.entity.Player
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.entity.PlayerMock
import java.io.File
import java.net.URLClassLoader
import java.util.function.Supplier
import java.util.function.UnaryOperator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// Compiled against the API, then run with TitleManager.jar as a dependent plugin would.
class AdventureConsumer : UnaryOperator<Component> {
    override fun apply(component: Component): Component {
        val gson = GsonComponentSerializer.gson()
        val name = HudText.fromAdventureJson(gson.serialize(component))
        val message = richText("Welcome ", color = "gold", bold = true, children = listOf(name, richText("!")))
        return gson.deserialize(HudText.toAdventureJson(message))
    }
}

class SidebarConsumer : Supplier<String> {
    override fun get(): String {
        val layout = sidebar {
            title("Server")
            row(Sidebar.Row(Sidebar.Formatted("Stats")))
            row {
                text("Player")
                value(richText("Alice", color = "aqua"))
            }
        }
        return (layout.rows.last().value as Sidebar.Literal).text.text
    }
}

class RichTextInteropTest {
    @Test
    fun `Kotlin plugins can build structured Sidebars with the packaged TitleManager jar`() {
        val consumer = SidebarConsumer::class.java
        loadPlugin(consumer).use {
            val plugin = it.loadClass(consumer.name).getConstructor().newInstance() as Supplier<*>
            assertEquals("Alice", plugin.get())
        }
    }

    @Test
    fun `packaged Actionbar crosses from relocated Adventure to the Paper player`() {
        val server = MockBukkit.mock()
        try {
            var received: Component? = null
            val player = object : PlayerMock(server, "Alice") {
                override fun sendActionBar(message: Component) {
                    received = message
                }
            }
            val greeting = Component.text("Welcome ", NamedTextColor.GOLD, TextDecoration.BOLD)
                .font(Key.key("hud:heading")).append(
                    Component.text("Alice", NamedTextColor.GREEN)
                        .decoration(TextDecoration.BOLD, false),
                )
            loadPlugin(AdventureConsumer::class.java).use { loader ->
                val type = loader.loadClass("dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi.BukkitApiRuntimeAdapter")
                val adapter = type.getConstructor(Server::class.java).newInstance(server)
                val gson = loader.loadClass("dev.tarkan.titlemanager.shaded.net.kyori.adventure.text.serializer.gson.GsonComponentSerializer")
                val json = GsonComponentSerializer.gson().serialize(greeting)
                val text = gson.getMethod("deserialize", Any::class.java).invoke(gson.getMethod("gson").invoke(null), json)
                type.methods.single { it.name == "sendActionBar" }.invoke(adapter, player, text)
                assertEquals(greeting, received)
            }
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `Paper detection rejects an unusable packaged serializer before the first player joins`() {
        loadPlugin(AdventureConsumer::class.java, missing = "dev.tarkan.titlemanager.shaded.com.google.gson.Gson").use { loader ->
            val type = loader.loadClass("dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi.PaperComponents")
            val detector = type.getField("Companion").get(null)
            val detect = detector.javaClass.getMethod("detect", ClassLoader::class.java)
            assertNull(detect.invoke(detector, Player::class.java.classLoader))
        }
    }

    private fun loadPlugin(consumer: Class<*>, missing: String? = null): URLClassLoader {
        val jar = File(System.getProperty("validator.jar")).toURI().toURL()
        val classes = consumer.protectionDomain.codeSource.location
        return object : URLClassLoader(arrayOf(jar, classes), javaClass.classLoader) {
            override fun loadClass(name: String, resolve: Boolean): Class<*> {
                if (name == missing) throw ClassNotFoundException(name)
                if (name == consumer.name || name.startsWith("dev.tarkan.titlemanager.")) {
                    return findLoadedClass(name) ?: findClass(name)
                }
                return super.loadClass(name, resolve)
            }
        }
    }

    @Test
    fun `a plugin exchanges Adventure content with the packaged TitleManager jar`() {
        val consumer = AdventureConsumer::class.java
        loadPlugin(consumer).use {
            @Suppress("UNCHECKED_CAST")
            val plugin = it.loadClass(consumer.name).getConstructor().newInstance() as UnaryOperator<Component>
            val name = Component.text("<Alice>", TextColor.color(0x12AB34))
                .font(Key.key("hud:heading")).decoration(TextDecoration.BOLD, false)
                .decorate(TextDecoration.ITALIC, TextDecoration.UNDERLINED)
                .append(Component.text("☆").decorate(TextDecoration.STRIKETHROUGH, TextDecoration.OBFUSCATED))
            val expected = Component.text("Welcome ", NamedTextColor.GOLD, TextDecoration.BOLD)
                .append(name).append(Component.text("!"))
            assertEquals(expected, plugin.apply(name.clickEvent(ClickEvent.runCommand("/test"))))
        }
    }
}
