import dev.tarkan.titlemanager.bukkit.api.HudText
import dev.tarkan.titlemanager.text.richText
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer
import java.io.File
import java.net.URLClassLoader
import java.util.function.UnaryOperator
import kotlin.test.Test
import kotlin.test.assertEquals

// Compiled against the API, then run with TitleManager.jar as a dependent plugin would.
class AdventureConsumer : UnaryOperator<Component> {
    override fun apply(component: Component): Component {
        val gson = GsonComponentSerializer.gson()
        val name = HudText.fromAdventureJson(gson.serialize(component))
        val message = richText("Welcome ", color = "gold", bold = true, children = listOf(name, richText("!")))
        return gson.deserialize(HudText.toAdventureJson(message))
    }
}

class RichTextInteropTest {
    @Test
    fun `a plugin exchanges Adventure content with the packaged TitleManager jar`() {
        val jar = File(System.getProperty("validator.jar")).toURI().toURL()
        val consumer = AdventureConsumer::class.java
        val classes = consumer.protectionDomain.codeSource.location
        val loader = object : URLClassLoader(arrayOf(jar, classes), javaClass.classLoader) {
            override fun loadClass(name: String, resolve: Boolean): Class<*> {
                if (name == consumer.name || name.startsWith("dev.tarkan.titlemanager.")) {
                    return findLoadedClass(name) ?: findClass(name)
                }
                return super.loadClass(name, resolve)
            }
        }
        loader.use {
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
