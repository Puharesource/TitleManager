import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertSame

class SharedCharacterAnimationTest {
    @Test
    fun `viewers sampling the same shine share its work while clocks and names stay independent`() {
        val server = MockBukkit.mock()
        try {
            val plugin = MockBukkit.load(TitleManagerPlugin::class.java)
            val alice = plugin.runtime.contexts.getContext(server.addPlayer("Alice"))
            val bob = plugin.runtime.contexts.getContext(server.addPlayer("Bob"))
            val settings = plugin.runtime.settings
            fun shine(text: String) = settings.miniMessageAnimations.parse(
                settings.intermediaryParser.parseLine("\${shine:[0;1;0][&3;&b]$text}"),
                TextFormat.MIXED,
                persistent = true,
            )

            val animation = shine("Lobby")
            val first = animation.singleIterationRenderers(alice, true)
            val second = animation.singleIterationRenderers(bob, true)
            val initial = first.first().item()
            assertSame(initial, second.first().item())
            val latest = first[4].item()
            assertNotEquals(initial, latest)
            assertSame(latest, second[4].item())
            assertEquals(initial, second.first().item())

            val names = shine("%{name}")
            assertNotEquals(
                names.singleIterationRenderers(alice, true).first().item(),
                names.singleIterationRenderers(bob, true).first().item(),
            )
        } finally {
            MockBukkit.unmock()
        }
    }
}
