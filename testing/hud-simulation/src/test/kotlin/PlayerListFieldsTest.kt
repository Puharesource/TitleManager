package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertEquals

class PlayerListFieldsTest {
    private val files = mapOf(
        "advanced.yml" to "usingConfig: true\ntextFormat: minimessage",
        "scoreboard.yml" to "enabled: false",
        "welcome-actionbar.yml" to "enabled: false",
        "welcome-title.yml" to "enabled: false",
    )

    @Test
    fun `visibility and world changes update one field per affected viewer`() {
        val fields = "header: '%{name} %{safe-online}/%{online}'\nfooter: '%{world-online}'"
        val trace = withScenarioFiles(files + ("player-list.yml" to fields)) { folder ->
            scenario("1.20.4", folder) {
                join("Alice", returning = true)
                join("Bob", returning = true)
                fun values(name: String) = client(name).apply { playerListOpen = true }.playerList!!.run { header to footer }
                advanceTo(5)
                assertEquals("Alice 2/2" to "2", values("Alice"))
                assertEquals("Bob 2/2" to "2", values("Bob"))
                visibility("Alice", "Bob", false)
                advanceTo(10)
                assertEquals("Alice 1/2" to "2", values("Alice"))
                assertEquals("Bob 2/2" to "2", values("Bob"))
                changeWorld("Bob", "island")
                advanceTo(15)
                assertEquals("Alice 1/2" to "1", values("Alice"))
                assertEquals("Bob 2/2" to "1", values("Bob"))
                advanceTo(100)
            }
        }
        assertEquals(HudWork(renders = 1, lookups = 1, conversions = 1, scheduled = 4, packets = 1, bytes = 17, formats = 1), trace.work(5L..9))
        assertEquals(HudWork(), trace.work(5L..9, "Bob"))
        assertEquals(HudWork(renders = 1, conversions = 1, scheduled = 4, packets = 1, bytes = 17, formats = 1), trace.work(10L..15, "Alice"))
        assertEquals(HudWork(), trace.work(16L..100))
    }

    @Test
    fun `an animated footer reuses the prepared header and preserves its font or fallback`() {
        val fields = "header: '<font:hud:rank>%{name|upper}</font>'\nfooter: '\${pulse}'"
        val inputs = files + mapOf(
            "player-list.yml" to fields,
            "animations/pulse.txt" to "[4]Blue\n[4]Gold\n",
        )
        for ((version, adapter) in listOf("1.20.4" to null, "1.20.4" to "nms-v1_20_R3", "1.8.8" to null)) {
            val trace = withScenarioFiles(inputs) { folder ->
                scenario(version, folder, adapter = adapter) {
                    join("Alice", returning = true)
                    join("Bob", returning = true)
                    for ((tick, expected) in listOf(4L to "Blue", 8L to "Gold", 12L to "Blue")) {
                        advanceTo(tick)
                        for (name in listOf("Alice", "Bob")) {
                            val list = client(name).apply { playerListOpen = true }.playerList!!
                            assertEquals(name.uppercase(), list.header)
                            assertEquals(expected, list.footer)
                            val font = if (version == "1.8.8") null else "hud:rank"
                            assertEquals(font, list.richHeader?.runs()?.single()?.style?.font)
                        }
                    }
                }
            }
            assertEquals(HudWork(renders = 1, conversions = 1, scheduled = 16, packets = 4, bytes = if (version == "1.8.8") 60 else 160), trace.work(5L..12))
        }
    }
}
