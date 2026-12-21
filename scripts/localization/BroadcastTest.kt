import dev.tarkan.titlemanager.bukkit.command.TitleManagerCommandDispatcher
import dev.tarkan.titlemanager.bukkit.command.actionbar.ActionbarBroadcastSubCommand
import dev.tarkan.titlemanager.bukkit.configuration.ActionbarConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.PlaceholderConfiguration
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.bukkit.command.CommandSender
import kotlin.test.Test
import kotlin.test.assertEquals

private fun broadcast(locale: String, vararg arguments: String): String {
    val plugin = mockk<TitleManagerPlugin>()
    every { plugin.server.onlinePlayers } returns emptyList()
    val sender = mockk<CommandSender>()
    val messages = mutableListOf<String>()
    every { sender.hasPermission(any<String>()) } returns true
    every { sender.sendMessage(capture(messages)) } returns Unit
    val dispatcher = TitleManagerCommandDispatcher(
        PlaceholderConfiguration(locale = locale),
        runCommand = { _, body -> runBlocking { body() } },
        subCommands = listOf(ActionbarBroadcastSubCommand(plugin, mockk(), ActionbarConfiguration())),
    )
    dispatcher.onCommand(sender, mockk(), "tm", arrayOf("bc", *arguments))
    return messages.single().replace(Regex("§."), "")
}

class BroadcastTest {
    @Test
    fun regionalDanish() {
        assertEquals("Du har udsendt actionbar titlen \"Hej {0}\".", broadcast("da-DK", "Hej", "{0}"))
    }

    @Test
    fun unknownLocale() {
        assertEquals("You have broadcast the actionbar title \"Hej\".", broadcast("fr-CA", "Hej"))
    }

    @Test
    fun missingDanishErrorWithLocalizedUsage() {
        assertEquals(
            "Invalid parameters. Correct usage: [-persistent | -duration=20t [-expiration=clear|fade]] <titel>",
            broadcast("da-DK"),
        )
    }
}

class MissingUsageTest {
    @Test
    fun missingKeyInTranslatedBundle() {
        assertEquals(
            "Invalid parameters. Correct usage: [-persistent | -duration=20t [-expiration=clear|fade]]" +
                " [-animationMode=loop|hold] [-message=<id>] [text]",
            broadcast("da-DK"),
        )
    }
}
