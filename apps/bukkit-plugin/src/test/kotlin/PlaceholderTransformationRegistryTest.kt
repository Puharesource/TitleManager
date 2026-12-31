import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import org.mockbukkit.mockbukkit.MockBukkit
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PlaceholderTransformationRegistryTest : TitleManagerPluginMockBukkitTestSupport() {
    @Test
    fun `a plugin transforms the result of a built-in before the next operation`() {
        val server = MockBukkit.mock()
        try {
            MockBukkit.load(TitleManagerPlugin::class.java)
            val owner = MockBukkit.createMockPlugin("Ranks")
            val player = CapturingPlayerMock(server, "Alice")
            server.addPlayer(player)
            val registry = TitleManagerServices.transformations(owner)
            registry.register(owner, "prefix", { args -> require(args.size == 1) }) { text, args ->
                args.single() + text
            }
            TitleManagerServices.require(owner).sendActionbar(player, "%{name|lower|prefix:guest |capitalize}")
            assertEquals("Guest alice", awaitNextActionBar(player))
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `registration rejects malformed names and explains collisions with built-ins and other plugins`() {
        MockBukkit.mock()
        try {
            MockBukkit.load(TitleManagerPlugin::class.java)
            val ranks = MockBukkit.createMockPlugin("Ranks")
            val tags = MockBukkit.createMockPlugin("Tags")
            val registry = TitleManagerServices.transformations(ranks)
            registry.register(ranks, "prefix", {}) { text, _ -> "VIP $text" }
            for ((name, hint) in mapOf("prefix" to "Ranks", "round" to "built-in", "bad:name" to "letters")) {
                val failure = assertFailsWith<IllegalArgumentException> {
                    registry.register(tags, name, {}) { _, _ -> "changed" }
                }
                assertContains(failure.message!!, name)
                assertContains(failure.message!!, hint)
            }
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `reload identifies the plugin and invalid arguments in a computed alias`() {
        MockBukkit.mock()
        try {
            val plugin = MockBukkit.load(TitleManagerPlugin::class.java)
            val owner = MockBukkit.createMockPlugin("Ranks")
            val registry = TitleManagerServices.transformations(owner)
            registry.register(owner, "prefix", { args ->
                require(args.size == 1) { "Expected one label." }
            }) { text, args -> args.single() + text }
            plugin.dataFolder.resolve("placeholders.yml").writeText("aliases: {badge: '%{name|prefix}'}")
            val failure = assertFailsWith<ConfigurationException> { plugin.reload() }
            assertContains(failure.message!!, "placeholders.yml: aliases.badge")
            assertContains(failure.message!!, "prefix")
            assertContains(failure.message!!, "Ranks")
            assertContains(failure.message!!, "Expected one label.")
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `disable retires only that owner and stale aliases and handles cannot use a replacement`() {
        val server = MockBukkit.mock()
        try {
            val plugin = MockBukkit.load(TitleManagerPlugin::class.java)
            val ranks = MockBukkit.createMockPlugin("Ranks")
            val tags = MockBukkit.createMockPlugin("Tags")
            val registry = TitleManagerServices.transformations(ranks)
            val old = registry.register(ranks, "rank", {}) { text, _ -> "VIP $text" }
            registry.register(tags, "tag", {}) { text, _ -> "[$text]" }
            plugin.dataFolder.resolve("placeholders.yml").writeText("aliases: {badge: '%{name|rank|default:Guest}'}")
            plugin.reload()
            val player = CapturingPlayerMock(server, "Alice")
            server.addPlayer(player)
            val api = TitleManagerServices.require(tags)
            api.sendActionbar(player, "%{badge|tag}")
            assertEquals("[VIP Alice]", awaitNextActionBar(player))

            server.pluginManager.disablePlugin(ranks)
            val replacement = TitleManagerServices.transformations(tags).register(tags, "rank", {}) { text, _ -> "Mod $text" }
            old.close()
            api.sendActionbar(player, "%{badge|tag} %{name|rank} %{name|upper}")
            assertEquals("[Guest] Mod Alice ALICE", awaitNextActionBar(player))

            replacement.close()
            registry.register(tags, "rank", {}) { text, _ -> "New $text" }
            plugin.reload()
            TitleManagerServices.require(tags).sendActionbar(player, "%{badge|tag}")
            assertEquals("[New Alice]", awaitNextActionBar(player))
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `a failing transformation recovers locally and reports the owner once`() {
        val server = MockBukkit.mock()
        try {
            MockBukkit.load(TitleManagerPlugin::class.java)
            val owner = MockBukkit.createMockPlugin("Ranks")
            val player = CapturingPlayerMock(server, "Alice")
            server.addPlayer(player)
            TitleManagerServices.transformations(owner).register(owner, "rank", {}) { _, _ -> error("Unavailable") }
            TitleManagerServices.transformations(owner).register(owner, "tag", {}) { _, _ -> throw CancellationException() }
            TitleManagerServices.require(owner).sendActionbar(
                player,
                "%{name|upper|rank} %{name|rank} %{name|tag|default:Guest} %{name|upper}",
            )
            assertEquals("Alice Alice Guest ALICE", awaitNextActionBar(player))
            val diagnostics = server.executeConsole("titlemanager", "diagnostics")
            val messages = generateSequence { diagnostics.sender.nextMessage() }.joinToString()
            assertContains(messages, "Placeholder 'name' failed")
            assertContains(messages, "rank")
            assertEquals(1, Regex("Ranks").findAll(messages).count())
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `a disabled owner and a retired registry cannot add operations`() {
        val server = MockBukkit.mock()
        try {
            val plugin = MockBukkit.load(TitleManagerPlugin::class.java)
            val ranks = MockBukkit.createMockPlugin("Ranks")
            val tags = MockBukkit.createMockPlugin("Tags")
            val registry = TitleManagerServices.transformations(ranks)
            server.pluginManager.disablePlugin(ranks)
            assertFailsWith<IllegalArgumentException> { registry.register(ranks, "rank", {}) { text, _ -> text } }
            server.pluginManager.disablePlugin(plugin)
            server.pluginManager.enablePlugin(plugin)
            TitleManagerServices.transformations(tags).register(tags, "tag", {}) { text, _ -> text }
            assertFailsWith<IllegalStateException> { registry.register(tags, "tag", {}) { text, _ -> text } }
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `a startup alias validates on load and serves repeated displays without revalidation`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java)
            val owner = MockBukkit.createMockPlugin("Ranks")
            val validations = AtomicInteger()
            TitleManagerServices.transformations(owner).register(owner, "prefix", { args ->
                require(args.size == 1) { "Expected one label." }
                validations.incrementAndGet()
            }) { text, args -> args.single() + text }
            plugin.dataFolder.mkdirs()
            plugin.dataFolder.resolve("placeholder.yml").writeText("aliases: {badge: '%{name|lower|prefix:guest |capitalize}'}")
            server.pluginManager.enablePlugin(plugin)
            val startupCount = validations.get()
            assertTrue(startupCount > 0)

            val player = CapturingPlayerMock(server, "Alice")
            server.addPlayer(player)
            val api = TitleManagerServices.require(owner)
            repeat(10) { index ->
                api.sendActionbar(player, "$index %{badge} %{badge|upper}")
                assertEquals("$index Guest alice GUEST ALICE", awaitNextActionBar(player))
            }
            assertEquals(startupCount, validations.get())
        } finally {
            MockBukkit.unmock()
        }
    }
}
