package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.announcer.AnnouncerService
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.NamedTextColor
import org.junit.jupiter.api.io.TempDir
import org.koin.core.context.GlobalContext
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class AnnouncementChatTest {
    @Test
    fun `a copied chat value resolves Vault aliases without applying legacy colours`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("announcer.yml").writeText(
            """
            enabled: true
            schedules:
              funds:
                initialDelay: 2t
                interval: 1h
                messages:
                  - chat:
                      - text: Balance
                        click: {action: copy_to_clipboard, value: 'A&b=%{money}'}
            """.trimIndent(),
        )
        scenario("1.20.4", folder, integrations = IntegrationResponses(balances = mapOf("Alice" to 1234.5))) {
            val alice = join("Alice", returning = true)
            advanceTo(5)
            assertEquals(ClickEvent.copyToClipboard("A&b=1,234.5"), alice.nextComponentMessage()?.compact()?.clickEvent())
        }
    }

    @Test
    fun `a chat-only notice delivers ordered personal lines with a formatted hover and link`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("announcer.yml").writeText(
            """
            enabled: true
            textFormat: minimessage
            messages:
              welcome:
                chat:
                  - 'Hello %{name}'
                  - text: '<aqua>Profile</aqua>'
                    hover: '<gray>View %{name}</gray>'
                    click: {action: open_url, value: 'https://example.com/%{name}'}
            schedules:
              greet: {initialDelay: 2t, interval: 1m, messages: [welcome]}
            """.trimIndent(),
        )
        for (version in listOf("1.8", "1.8.8", "1.12.2", "1.15.2", "1.16.5", "1.17.1", "1.20.4")) {
            scenario(version, folder) {
                val players = listOf(join("Alice", returning = true), join("Bob", returning = true))
                advanceTo(5)
                for (player in players) {
                    assertEquals("Hello ${player.name}", player.nextMessage())
                    val received = assertNotNull(player.nextComponentMessage()).compact()
                    assertEquals(
                        Component.text("Profile", NamedTextColor.AQUA)
                            .hoverEvent(Component.text("View ${player.name}", NamedTextColor.GRAY))
                            .clickEvent(ClickEvent.openUrl("https://example.com/${player.name}")),
                        received,
                    )
                    assertNull(player.nextMessage())
                }
            }
        }
    }

    @Test
    fun `a delayed notice suggests and copies once even when cancelled after delivery`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        for (feature in listOf("player-list", "scoreboard", "welcome-title", "welcome-actionbar")) {
            folder.resolve("$feature.yml").writeText("enabled: false")
        }
        folder.resolve("animations/offer.txt").apply {
            parentFile.mkdirs()
            writeText("[0;2;0]Invite %{online}\n[0;2;0]%{papi:hud_rank}")
        }
        folder.resolve("announcer.yml").writeText(
            """
            enabled: true
            schedules:
              greet:
                initialDelay: 2t
                interval: 1h
                messages:
                  - actionbar: Ready
                    delay: 4t
                    chat:
                      - text: '${'$'}{offer}'
                        click: {action: suggest_command, value: '/invite %{name}'}
                      - text: Token
                        click: {action: copy_to_clipboard, value: 'A&b=%{name}'}
            """.trimIndent(),
        )
        val ranks = IntegrationResponses(ranks = mapOf("Alice" to "guide"))
        scenario("1.20.4", folder, integrations = ranks) {
            val alice = join("Alice", returning = true)
            advanceTo(4)
            assertNull(alice.nextMessage())
            val late = join("Late", returning = true)
            advanceTo(7)
            assertEquals("Ready", client("Alice").actionbar)
            val reference = checkNotNull(javaClass.getResource("/paper/1.20.4-api.hex")).readText()
                .lineSequence().first { it.startsWith("2 ") }.substringAfter(' ')
            val packet = packets("Alice").last()
            assertEquals(reference, packet.id.toString(16) + packet.payload.toHexString())
            assertEquals(true, GlobalContext.get().get<AnnouncerService>().cancel("greet"))
            advanceTo(100)
            assertEquals(
                Component.text("Invite 2").clickEvent(ClickEvent.suggestCommand("/invite Alice")),
                alice.nextComponentMessage()?.compact(),
            )
            assertEquals(
                Component.text("Token").clickEvent(ClickEvent.copyToClipboard("A&b=Alice")),
                alice.nextComponentMessage()?.compact(),
            )
            assertNull(alice.nextMessage())
            assertNull(late.nextMessage())
            assertEquals(0, placeholderRequests)
        }
    }

    @Test
    fun `copy displays its value and reports a fallback before 1_15 without losing the next line`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("announcer.yml").writeText(
            """
            enabled: true
            schedules:
              greet:
                initialDelay: 2t
                interval: 1h
                messages:
                  - chat:
                      - text: Code
                        click: {action: copy_to_clipboard, value: 'A-%{name}'}
                      - text: Redeem
                        click: {action: suggest_command, value: '/redeem A-%{name}'}
            """.trimIndent(),
        )
        for (version in listOf("1.8.8", "1.14.4", "1.15.2")) {
            scenario(version, folder) {
                val alice = join("Alice", returning = true)
                advanceTo(5)
                if (version == "1.15.2") {
                    assertEquals(ClickEvent.copyToClipboard("A-Alice"), alice.nextComponentMessage()?.compact()?.clickEvent())
                } else {
                    assertEquals("Code (A-Alice)", alice.nextMessage())
                    assertContains(assertNotNull(hudWarning), "copy_to_clipboard")
                }
                assertEquals(ClickEvent.suggestCommand("/redeem A-Alice"), alice.nextComponentMessage()?.compact()?.clickEvent())
            }
        }
    }

    @Test
    fun `a non-web URL after substitution omits only the link`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("announcer.yml").writeText(
            """
            enabled: true
            schedules:
              greet:
                initialDelay: 2t
                interval: 1h
                messages:
                  - chat:
                      - text: Support
                        hover: Contact
                        click: {action: open_url, value: '%{name}://example.com'}
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            val alice = join("Alice", returning = true)
            advanceTo(5)
            assertEquals(
                Component.text("Support").hoverEvent(Component.text("Contact")),
                alice.nextComponentMessage()?.compact(),
            )
            assertContains(assertNotNull(hudWarning), "open_url")
        }
    }
}
