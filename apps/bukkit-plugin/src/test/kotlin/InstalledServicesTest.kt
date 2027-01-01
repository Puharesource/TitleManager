import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.bukkit.api.testing.TitleRecorder
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.engine.text.richText
import dev.tarkan.titlemanager.minecraft.hud.title.Title
import dev.tarkan.titlemanager.text.toMinecraft
import dev.tarkan.titlemanager.time.Timing
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.entity.PlayerMock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class InstalledServicesTest : TitleManagerPluginMockBukkitTestSupport() {
    @Test
    fun `optional and required discovery share a handle through reload until disable`() {
        val server = MockBukkit.mock()
        try {
            val quest = MockBukkit.createMockPlugin("Quest")
            assertNull(TitleManagerServices.findFor(quest))
            assertFailsWith<IllegalStateException> { TitleManagerServices.requireFor(quest) }
            val installed = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val advanced = installed.dataFolder.resolve("advanced.yml")
            writeInvalidAdvancedConfig(advanced.toPath())
            server.pluginManager.enablePlugin(installed)
            assertNull(TitleManagerServices.findFor(quest))
            advanced.writeText("usingConfig: false")
            installed.reload()
            val manager = TitleManagerServices.requireFor(quest)
            installed.reload()
            assertSame(manager, TitleManagerServices.findFor(quest))
            server.pluginManager.disablePlugin(installed)
            assertNull(TitleManagerServices.findFor(quest))
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `a static Title has no timer and only its current owner clears it after reload`() {
        val server = MockBukkit.mock()
        try {
            val installed = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            installed.dataFolder.resolve("advanced.yml").writeText("usingConfig: false")
            server.pluginManager.enablePlugin(installed)
            val quest = MockBukkit.createMockPlugin("Quest")
            val combat = MockBukkit.createMockPlugin("Combat")
            val alice = server.addPlayer("Alice")
            val first = TitleManagerServices.requireFor(quest).titles
            val second = TitleManagerServices.requireFor(combat).titles
            val pending = server.scheduler.pendingTasks.size
            val old = first.show(alice, Title(richText("Quest")))
            val current = second.show(alice, Title(richText("Combat")))
            assertEquals("Quest", alice.nextTitle())
            assertEquals("Combat", alice.nextTitle())
            assertEquals(pending, server.scheduler.pendingTasks.size)
            installed.reload()
            server.pluginManager.disablePlugin(quest)
            assertTrue(old.isClosed)
            assertFalse(current.isClosed)
            old.close()
            assertFailsWith<IllegalStateException> { first.show(alice, Title(richText("Stale"))) }
            assertNull(alice.nextTitle())
            server.pluginManager.disablePlugin(combat)
            assertTrue(current.isClosed)
            assertEquals("", alice.nextTitle())
            current.close()
            assertNull(alice.nextTitle())
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `disable retires only that owner's transformations and pending callbacks`() {
        val server = MockBukkit.mock()
        try {
            val installed = MockBukkit.load(TitleManagerPlugin::class.java)
            val quest = MockBukkit.createMockPlugin("Quest")
            val first = TitleManagerServices.requireFor(quest)
            val second = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Combat"))
            val old = first.transformations.register("quest", {}) { value, _ -> "Quest $value" }
            second.transformations.register("combat", {}) { value, _ -> "Combat $value" }
            val callbacks = mutableListOf<String>()
            first.after(2) { callbacks += "Quest" }
            second.after(2) { callbacks += "Combat" }
            installed.reload()
            server.pluginManager.disablePlugin(quest)
            assertFailsWith<IllegalStateException> { first.after(1) {} }
            second.transformations.register("quest", {}) { value, _ -> value }
            old.close()
            for (name in listOf("quest", "combat")) {
                assertFailsWith<IllegalArgumentException> { second.transformations.register(name, {}) { value, _ -> value } }
            }
            server.scheduler.performTicks(3)
            assertEquals(listOf("Combat"), callbacks)
            second.after(1) { callbacks += "Late" }
            server.pluginManager.disablePlugin(installed)
            server.scheduler.performTicks(3)
            assertEquals(listOf("Combat"), callbacks)
            assertFailsWith<IllegalStateException> { second.after(1) {} }
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `a consumer can test Title replacement without installing any services`() {
        val server = MockBukkit.mock()
        try {
            val alice = server.addPlayer("Alice")
            val recorder = TitleRecorder()
            val old = recorder.titles.show(alice, Title(richText("Quest")))
            val current = recorder.titles.show(alice, Title(richText("Combat")))
            old.close()
            assertEquals("Combat", recorder.current(alice)?.text?.plainText())
            assertNull(alice.nextTitle())
            val formatted = recorder.titles.show(alice, "Hello %{name}", "Guide", Timing.createStatic(500u))
            assertTrue(current.isClosed)
            assertEquals("Hello %{name}", recorder.current(alice)?.text?.plainText())
            assertEquals("Guide", recorder.current(alice)?.subtitle?.plainText())
            assertEquals(10, recorder.current(alice)?.stay)
            recorder.titles.show(alice, richText("Literal").toMinecraft()).use {
                assertTrue(formatted.isClosed)
                assertEquals("Literal", recorder.current(alice)?.text?.plainText())
                assertNull(recorder.current(alice)?.subtitle)
            }
            assertNull(recorder.current(alice))
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `one failed Title clear cannot interrupt provider shutdown`() {
        val server = MockBukkit.mock()
        try {
            val installed = MockBukkit.load(TitleManagerPlugin::class.java)
            val manager = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Quest"))
            val alice = object : PlayerMock(server, "Alice") {
                var failOnce = true

                override fun sendTitle(title: String?, subtitle: String?, fadeIn: Int, stay: Int, fadeOut: Int) {
                    if (title.isNullOrEmpty() && failOnce) {
                        failOnce = false
                        error("writer unavailable")
                    }
                }
            }
            server.addPlayer(alice)
            manager.titles.show(alice, Title(richText("Quest")))
            server.pluginManager.disablePlugin(installed)
            assertNull(TitleManagerServices.findFor(installed))
            assertFailsWith<IllegalStateException> { manager.after(1) {} }
        } finally {
            MockBukkit.unmock()
        }
    }
}
