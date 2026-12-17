import dev.tarkan.titlemanager.bukkit.announcer.AnnouncementAudience
import dev.tarkan.titlemanager.bukkit.announcer.AnnouncementDisplays
import dev.tarkan.titlemanager.bukkit.announcer.AnnouncerService
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.AnnouncementChatLine
import dev.tarkan.titlemanager.bukkit.configuration.DisplayMessage
import dev.tarkan.titlemanager.bukkit.configuration.MessageActionbar
import dev.tarkan.titlemanager.bukkit.configuration.MessageBossBar
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.koin.core.context.GlobalContext
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.Test
import kotlin.test.assertEquals

class AnnouncementDeliveryTest : TitleManagerPluginMockBukkitTestSupport() {
    private class Displays : AnnouncementDisplays {
        val chat = mutableListOf<String>()
        val visible = mutableSetOf<String>()
        val hidden = mutableSetOf<String>()
        var bar: AnnouncementAudience? = null
        private var barExpires = 0L

        fun remaining(player: Player): Long? {
            val audience = bar ?: return null
            return if (player.uniqueId in audience) barExpires - tick() else null
        }

        private fun tick() = MockBukkit.getMock()!!.scheduler.currentTick.toLong()

        private fun show(player: Player, text: String): AutoCloseable {
            val value = "${player.name}: $text"
            visible += value
            return AutoCloseable { visible -= value }
        }

        override fun title(player: Player, message: DisplayMessage) = show(player, message.title!!)

        override fun actionbar(player: Player, bar: MessageActionbar) =
            if (player.name in hidden) null else show(player, bar.text)

        override fun bossBar(audience: AnnouncementAudience, bar: MessageBossBar, owner: Plugin): AutoCloseable {
            barExpires = tick() + requireNotNull(bar.definition.duration).quantity
            this.bar = audience
            return AutoCloseable { this.bar = null }
        }

        override fun chat(player: Player, lines: List<AnnouncementChatLine>) {
            for (line in lines) chat += "${player.name}: ${line.text}"
        }
    }

    @Test
    fun `one global bar serves late joiners while other displays use the original players and current preferences`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            plugin.dataFolder.mkdirs()
            plugin.dataFolder.resolve("announcer.yml").writeText("""
                enabled: false
                messages:
                  notice:
                    title: News
                    delay: 4t
                    actionbar: Bonus
                    bossBar: {text: Sale, delay: 2t, duration: 10t}
                    chat: [One, Two]
            """.trimIndent())
            server.pluginManager.enablePlugin(plugin)
            val alice = server.addPlayer("Alice")
            server.addPlayer("Bob")
            val displays = Displays()
            val manager = GlobalContext.get().get<ConfigurationManager>()
            AnnouncerService(plugin, manager, GlobalContext.get().get(), displays).use { service ->
                val activation = service.broadcast(manager.announcements.messages.getValue("notice"))
                performMockBukkitTicks(2)
                assertEquals(AnnouncementAudience.Server, displays.bar)
                assertEquals(emptyList(), displays.chat)
                val late = server.addPlayer("Late")
                displays.hidden += "Bob"
                performMockBukkitTicks(2)
                assertEquals(8L, displays.remaining(alice))
                assertEquals(8L, displays.remaining(late))
                assertEquals(setOf("Alice: News", "Alice: Bonus", "Bob: News"), displays.visible)
                assertEquals(listOf("Alice: One", "Alice: Two", "Bob: One", "Bob: Two"), displays.chat.sorted())
                activation.cancel()
                performMockBukkitTicks(10)
                assertEquals(null, displays.bar)
                assertEquals(emptySet(), displays.visible)
                assertEquals(listOf("Alice: One", "Alice: Two", "Bob: One", "Bob: Two"), displays.chat.sorted())
            }
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `personal and targeted delivery snapshot distinct audiences even with a single recipient`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            plugin.dataFolder.mkdirs()
            plugin.dataFolder.resolve("announcer.yml").writeText("""
                messages:
                  notice:
                    delay: 2t
                    bossBar: {text: Sale, duration: 10t}
                    chat: [Notice]
            """.trimIndent())
            server.pluginManager.enablePlugin(plugin)
            val alice = server.addPlayer("Alice")
            val bob = server.addPlayer("Bob")
            val displays = Displays()
            val manager = GlobalContext.get().get<ConfigurationManager>()
            AnnouncerService(plugin, manager, GlobalContext.get().get(), displays).use { service ->
                val notice = manager.announcements.messages.getValue("notice")
                val group = mutableListOf(alice, alice)
                val targeted = service.broadcast(notice, group)
                group.add(bob)
                performMockBukkitTicks(2)
                assertEquals(AnnouncementAudience.Targeted(setOf(alice.uniqueId)), displays.bar)
                assertEquals(null, displays.remaining(bob))
                assertEquals(listOf("Alice: Notice"), displays.chat)
                targeted.cancel()
                service.send(notice, bob)
                performMockBukkitTicks(2)
                assertEquals(AnnouncementAudience.Personal(bob.uniqueId), displays.bar)
                assertEquals(null, displays.remaining(alice))
                assertEquals(listOf("Alice: Notice", "Bob: Notice"), displays.chat)
            }
        } finally {
            MockBukkit.unmock()
        }
    }
}
