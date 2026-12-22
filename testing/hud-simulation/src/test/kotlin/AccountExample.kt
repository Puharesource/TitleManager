package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.PlayerList
import java.io.File
import kotlin.test.assertEquals

internal object AccountExample {
    val initial = IntegrationResponses(
        balances = mapOf("Alice" to 1234.565, "Bob" to -15.75),
        ranks = mapOf("Alice" to "senior_builder"),
    )
    val alice = EnvironmentInput.Player("Alice", health = 15.75, maxHealth = 20.0)

    fun install(folder: File) {
        File(System.getProperty("hudExamples"), "account").copyRecursively(folder)
        folder.resolve("advanced.yml").writeText("usingConfig: true")
    }

    fun check(alice: PlayerList, bob: PlayerList) {
        assertEquals("§aSenior Builder · $1.234,57", alice.header)
        assertEquals("Health 78.75 / 78.8%", alice.footer)
        assertEquals("§aGuest · $-15,75", bob.header)
        assertEquals("Health 100 / 100%", bob.footer)
    }
}
