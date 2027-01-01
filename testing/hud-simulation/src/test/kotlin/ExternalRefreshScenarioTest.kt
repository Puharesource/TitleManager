package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationLoadException
import dev.tarkan.titlemanager.hud.PlayerListPacket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ExternalRefreshScenarioTest {
    @Test
    fun `a failed balance sample shares its refresh while a missing group stays optional`() {
        val files = mapOf(
            "advanced.yml" to "usingConfig: true",
            "scoreboard.yml" to "enabled: false",
            "player-list.yml" to "header: '%{balance|default:N/A} %{money|default:unknown}'\nfooter: '%{group|default:Guest}'",
        )
        withScenarioFiles(files) { folder ->
            fun economy(value: Double) = IntegrationResponses(balances = mapOf("Alice" to value))
            scenario("1.20.4", folder, integrations = economy(Double.NaN)) {
                join("Alice")
                advanceTo(5)
                fun list() = client("Alice").apply { playerListOpen = true }.playerList!!
                assertEquals("N/A unknown", list().header)
                assertEquals("Guest", list().footer)
                assertEquals(1, balanceRequests)
                val report = commandWithFeedback("tm diagnostics", null).message.orEmpty()
                assertTrue("Vault=partial (economy=active, permissions=inactive)" in report, report)
                assertTrue(report.lineSequence().any { "Vault balance" in it && "failed=1" in it }, report)
                assertTrue(report.lineSequence().any { "Vault group" in it && "missing=1" in it }, report)
                integrations(economy(0.0))
                advanceTo(45)
                assertEquals("0 0", list().header)
                assertEquals("Guest", list().footer)
                assertEquals(3, balanceRequests)
                assertEquals(2, decoded("Alice").filterIsInstance<PlayerListPacket.HeaderFooter>().size)
                assertEquals(0, placeholderRequests)
            }
        }
    }

    @Test
    fun `a structured legacy row keeps its raw alias in sync with a transformed Sidebar value`() {
        val files = mapOf(
            "advanced.yml" to "usingConfig: true\ntextFormat: legacy",
            "placeholder.yml" to "aliases: {badge: '[%hud_rank%]'}",
            "player-list.yml" to "enabled: false",
            "scoreboard.yml" to "title: Stats\nrows: [{text: '%{badge}'}, {text: 'Rank', value: '%{papi:hud_rank|upper}'}]",
        )
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder, integrations = IntegrationResponses(ranks = mapOf("Alice" to "Guest"))) {
                join("Alice")
                advanceTo(4)
                integrations(IntegrationResponses(ranks = mapOf("Alice" to "Guide")))
                advanceTo(24)
                val rows = client("Alice").sidebar!!.rows
                assertEquals("[Guide]", rows.first().text)
                assertEquals("GUIDE", rows.last().value)
                assertEquals(2, placeholderRequests)
            }
        }
    }

    @Test
    fun `a live counter refreshes the same request as a transformed value on its tick deadline`() {
        val files = mapOf(
            "advanced.yml" to "usingConfig: true\ntextFormat: minimessage",
            "placeholder.yml" to "refreshIntervals: {'%{papi:hud_balance}': 4t}",
            "player-list.yml" to $$"header: '${counter:[ticks=1,hold=0]%{papi:hud_balance|fixed:0}}'\nfooter: '%{papi:hud_balance|fixed:1}'\nupdateInterval: 50ms",
            "scoreboard.yml" to "enabled: false",
        )
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder, integrations = IntegrationResponses(balances = mapOf("Alice" to 3.0))) {
                join("Alice")
                advanceTo(3)
                integrations(IntegrationResponses(balances = mapOf("Alice" to 4.0)))
                advanceTo(24)
                val list = client("Alice").apply { playerListOpen = true }.playerList!!
                assertEquals("4", list.header.replace(Regex("§."), ""))
                assertEquals("4.0", list.footer)
                assertEquals(6, placeholderRequests)
            }
        }
    }

    @Test
    fun `a replacement Title in the same tick takes a fresh sample across both spellings`() {
        fun values(role: String) = IntegrationResponses(ranks = mapOf("Alice" to role))
        scenario("1.20.4", integrations = values("Guest")) {
            val alice = join("Alice")
            api.titles.show(alice, "%{papi:hud_rank|upper}", "%hud_rank%")
            integrations(values("Guide"))
            api.titles.show(alice, "%{papi:hud_rank|upper}", "%hud_rank%")
            advanceTo(2)
            assertEquals("GUIDE", client("Alice").title)
            assertEquals("Guide", client("Alice").subtitle)
            assertEquals(2, placeholderRequests)
        }
    }

    @Test
    fun `a legacy alias alone and a background Actionbar respect the same tick override`() {
        val files = mapOf(
            "advanced.yml" to "usingConfig: true\ntextFormat: legacy",
            "placeholder.yml" to "refreshIntervals: {'%{papi:hud_rank}': 10t}\naliases: {rank: '%hud_rank%'}",
            "player-list.yml" to "header: '%{rank}'\nfooter: ''",
            "scoreboard.yml" to "enabled: false",
            "welcome-actionbar.yml" to "enabled: false",
            "actionbar.yml" to "enabled: true\ntext: '%{papi:hud_rank|upper} %hud_rank%'\nupdateInterval: 100ms",
        )
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder, integrations = IntegrationResponses(ranks = mapOf("Alice" to "Guest"))) {
                timing(tps = 10)
                join("Alice", returning = true)
                advanceTo(4)
                integrations(IntegrationResponses(ranks = mapOf("Alice" to "Guide")))
                fun list() = client("Alice").apply { playerListOpen = true }.playerList!!
                advanceTo(8)
                assertEquals("Guest", list().header)
                assertEquals("GUEST Guest", client("Alice").actionbar)
                val initial = placeholderRequests
                assertTrue(initial in 1..2)
                advanceTo(14)
                assertEquals("Guide", list().header)
                assertEquals("GUIDE Guide", client("Alice").actionbar)
                assertEquals(initial * 2, placeholderRequests)
            }
        }
    }

    @Test
    fun `persistent Boss bars and a fresh Title resolve each request once before transforming`() {
        val files = mapOf(
            "advanced.yml" to "usingConfig: true\ntextFormat: minimessage",
            "placeholder.yml" to "refreshIntervalsMilliseconds: {'%{papi:hud_rank}': 2000}",
            "player-list.yml" to "enabled: false",
            "scoreboard.yml" to "enabled: false",
            "boss-bars.yml" to "enabled: true\nbars: {live: {type: persistent, text: '%hud_rank% %{papi:hud_rank|upper}'}}",
        )
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder, integrations = IntegrationResponses(ranks = mapOf("Alice" to "Guest"))) {
                val alice = join("Alice")
                advanceTo(8)
                integrations(IntegrationResponses(ranks = mapOf("Alice" to "Guide")))
                advanceTo(23)
                assertEquals("Guest GUEST", client("Alice").bossBars.single().text)
                assertEquals(1, placeholderRequests)
                api.titles.show(alice, "%hud_rank% %{papi:hud_rank|upper}", "%{papi:hud_rank|lower}")
                advanceTo(26)
                assertEquals("Guide GUIDE", client("Alice").title)
                assertEquals("guide", client("Alice").subtitle)
                assertEquals(2, placeholderRequests)
                advanceTo(45)
                assertEquals("Guide GUIDE", client("Alice").bossBars.single().text)
                assertEquals(3, placeholderRequests)
            }
        }
    }

    @Test
    fun `legacy and rich fields respect tick and elapsed deadlines through aliases at ten TPS`() {
        fun values(role: String, coins: Double) = IntegrationResponses(mapOf("Alice" to coins), mapOf("Alice" to role))
        for (format in listOf("legacy", "minimessage")) {
            val files = mapOf(
                "advanced.yml" to "usingConfig: true\ntextFormat: $format",
                "placeholders.yml" to "refreshIntervals: {'%hud_rank%': 10, '%{balance}': 500ms}\naliases: {rank: '%hud_rank%'}",
                "player-list.yml" to "header: '%{rank} %{papi:hud_rank|upper}'\nfooter: '%{money|fixed:1} %{balance}'",
                "scoreboard.yml" to "enabled: false",
            )
            withScenarioFiles(files) { folder ->
                scenario("1.20.4", folder, integrations = values("Guest", 3.0)) {
                    timing(tps = 10)
                    join("Alice")
                    advanceTo(3)
                    integrations(values("Staff", 12.0))
                    fun list() = client("Alice").apply { playerListOpen = true }.playerList!!
                    advanceTo(8)
                    assertEquals("Guest GUEST", list().header, format)
                    assertEquals("12.0 12", list().footer, format)
                    assertEquals(1, placeholderRequests)
                    assertEquals(2, balanceRequests)
                    advanceTo(13)
                    assertEquals("Staff STAFF", list().header, format)
                    assertEquals(2, placeholderRequests)
                    assertEquals(3, balanceRequests)
                }
            }
        }
    }

    @Test
    fun `raw and transformed ranks share the configured elapsed interval and actual provider costs`() {
        val files = mapOf(
            "advanced.yml" to "usingConfig: true\ntextFormat: minimessage",
            "placeholder.yml" to "refreshIntervals: {'%{papi:hud_rank}': 500ms}\naliases: {rank: '%hud_rank%'}",
            "player-list.yml" to "header: '10% %hud_rank% %{papi:hud_rank|upper}'\nfooter: '%{rank|lower}'",
            "scoreboard.yml" to "enabled: false",
        )
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder, integrations = IntegrationResponses(ranks = mapOf("Alice" to "Guide"))) {
                join("Alice")
                advanceTo(4)
                fun list() = client("Alice").apply { playerListOpen = true }.playerList!!
                assertEquals("10% Guide GUIDE", list().header)
                integrations(IntegrationResponses(ranks = mapOf("Alice" to "Staff")))
                advanceTo(9)
                assertEquals("guide", list().footer)
                assertEquals(1, placeholderRequests)
                advanceTo(15)
                assertEquals("10% Staff STAFF", list().header)
                assertEquals("staff", list().footer)
                assertEquals(2, placeholderRequests)
                val sender = simulation.executeConsole("titlemanager", "diagnostics").sender
                assertTrue(generateSequence { sender.nextMessage() }.any { "PlaceholderAPI hud" in it && "2 calls" in it })
            }
        }
    }

    @Test
    fun `legacy custom value rows and Boss bars refresh raw tokens at the default interval`() {
        val files = mapOf(
            "advanced.yml" to "usingConfig: true\ntextFormat: legacy",
            "player-list.yml" to "enabled: false",
            "scoreboard.yml" to "title: Stats\nrows: [{text: '%hud_rank%', value: '%{balance}'}]",
            "boss-bars.yml" to "enabled: true\nbars: {live: {type: persistent, text: '%hud_rank%'}}",
        )
        fun values(rank: String, coins: Double) = IntegrationResponses(mapOf("Alice" to coins), mapOf("Alice" to rank))
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder, integrations = values("Guest", 3.0)) {
                join("Alice")
                advanceTo(4)
                integrations(values("Guide", 4.0))
                advanceTo(19)
                assertEquals(2, placeholderRequests)
                assertEquals(1, balanceRequests)
                advanceTo(25)
                val row = client("Alice").sidebar!!.rows.single()
                assertEquals("Guide", row.text)
                assertEquals("4", row.value)
                assertEquals("Guide", client("Alice").bossBars.single().text)
                assertEquals(4, placeholderRequests)
                assertEquals(2, balanceRequests)
            }
        }
    }

    @Test
    fun `rich displays refresh external fields independently of adjacent animations`() {
        val files = mapOf(
            "advanced.yml" to "usingConfig: true\ntextFormat: minimessage",
            "placeholder.yml" to "refreshIntervalsMilliseconds: {'%hud_rank%': 500, '%{balance}': 1500}",
            "animations/fast.txt" to "[1]A\n[1]B",
            "player-list.yml" to "header: '<green>%hud_rank%</green>'\nfooter: '\${fast}'\nupdateIntervalMilliseconds: 50",
            "scoreboard.yml" to "title: Stats\nrows: [{text: '%hud_rank%', value: '%{money}'}]",
            "boss-bars.yml" to "enabled: true\nbars: {live: {type: persistent, text: '%hud_rank%'}}",
        )
        fun values(rank: String, coins: Double) = IntegrationResponses(mapOf("Alice" to coins), mapOf("Alice" to rank))
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder, integrations = values("Guest", 3.0)) {
                join("Alice")
                advanceTo(4)
                val initial = placeholderRequests
                assertEquals(1, balanceRequests)
                integrations(values("Guide", 4.0))
                advanceTo(9)
                fun header() = client("Alice").apply { playerListOpen = true }.playerList!!.header
                assertEquals("§aGuest", header())
                assertEquals(initial, placeholderRequests)
                advanceTo(14)
                assertEquals("§aGuide", header())
                assertEquals("Guide", client("Alice").sidebar!!.rows.single().text)
                assertEquals("Guide", client("Alice").bossBars.single().text)
                assertEquals(initial * 2, placeholderRequests)
                assertEquals(1, balanceRequests)
                advanceTo(34)
                assertEquals(2, balanceRequests)
                assertEquals(initial * 4, placeholderRequests)
                val sender = simulation.executeConsole("titlemanager", "diagnostics").sender
                val lines = generateSequence { sender.nextMessage() }.toList()
                assertTrue(lines.any { "PlaceholderAPI hud" in it && "${initial * 4} calls" in it })
                assertTrue(lines.any { "Vault balance" in it && "2 calls" in it })
            }
        }
    }

    @Test
    fun `a static Sidebar row and a header with an animated footer refresh only when due`() {
        val files = mapOf("animations/footer.txt" to "[0;4;0]Blue\n[0;4;0]Gold")
        val initial = IntegrationResponses(ranks = mapOf("Alice" to "Guest", "Bob" to "Staff"))
        val trace = withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder, integrations = initial) {
                api.sidebars.show(join("Alice"), "Stats", listOf("Rank %hud_rank%"))
                api.playerLists.show(join("Bob"), "%hud_rank%", "\${footer}")
                fun overlay() = client("Bob").apply { playerListOpen = true }.playerList!!
                advanceTo(6)
                assertEquals("Rank Guest", client("Alice").sidebar!!.rows.single().text)
                assertEquals("Gold", overlay().footer)
                assertEquals("Staff", overlay().header)
                integrations(IntegrationResponses(ranks = mapOf("Alice" to "Guide", "Bob" to "Admin")))
                advanceTo(19)
                assertEquals("Rank Guest", client("Alice").sidebar!!.rows.single().text)
                assertEquals("Staff", overlay().header)
                advanceTo(23)
                assertEquals("Rank Guide", client("Alice").sidebar!!.rows.single().text)
                assertEquals("Admin", overlay().header)
                advanceTo(43)
                disconnect("Alice")
                disconnect("Bob")
                advanceTo(100)
            }
        }
        assertEquals(
            HudWork(renders = 3, lookups = 3, conversions = 3, scheduled = 6, packets = 8, bytes = 335),
            trace.work(player = "Alice"),
        )
        assertEquals(
            HudWork(renders = 4, lookups = 3, conversions = 13, scheduled = 34, packets = 11, bytes = 176, preparedFrames = 2),
            trace.work(player = "Bob"),
        )
        assertEquals(HudWork(), trace.work(45L..100))
    }

    @Test
    fun `reload changes individual intervals while invalid intervals preserve live lookups`() {
        fun responses(rank: String, coins: Double) = IntegrationResponses(
            balances = mapOf("Alice" to coins),
            ranks = mapOf("Alice" to rank),
        )
        fun config(rankMillis: Long) = mapOf(
            "advanced.yml" to "usingConfig: true",
            "player-list.yml" to "enabled: false",
            "scoreboard.yml" to "title: Stats\ncontent: '%hud_rank% %{money} %{balance} %hud_missing%'",
            "placeholder.yml" to """
                refreshIntervalsMilliseconds:
                  '%hud_rank%': $rankMillis
                  '%{balance}': 2000
                  '%hud_missing%': 10000
            """.trimIndent(),
        )
        val trace = scenario("1.20.4", integrations = responses("Guide", 1234.5)) {
            join("Alice")
            advanceTo(5)
            reload(config(500))
            fun row() = client("Alice").sidebar!!.rows.single().text
            advanceTo(9)
            assertEquals("Guide 1,234.5 1,234.5 %hud_missing%", row())
            integrations(responses("Admin", 42.0))
            assertFailsWith<ConfigurationLoadException> { reload(config(0)) }
            assertFailsWith<ConfigurationLoadException> {
                reload(config(500) + ("placeholder.yml" to "refreshIntervalsMilliseconds:\n  '%{name}': 500"))
            }
            advanceTo(14)
            assertEquals("Guide 1,234.5 1,234.5 %hud_missing%", row())
            advanceTo(18)
            assertEquals("Admin 1,234.5 1,234.5 %hud_missing%", row())
            advanceTo(48)
            assertEquals("Admin 42 42 %hud_missing%", row())
            reload(config(1500))
            advanceTo(51)
            integrations(responses("Owner", 42.0))
            advanceTo(77)
            assertEquals("Admin 42 42 %hud_missing%", row())
            advanceTo(81)
            assertEquals("Owner 42 42 %hud_missing%", row())
        }
        // One lookup for both Vault aliases. A successful reload replaces every old timer.
        assertEquals(8, trace.work(5L..47).lookups)
        assertEquals(4, trace.work(48L..81).lookups)
    }

    @Test
    fun `diagnostics show the slowest provider calls without values and reset on reload`() {
        val responses = IntegrationResponses(mapOf("Alice" to 56.0), mapOf("Alice" to "Guide"))
        scenario("1.20.4", integrations = responses) {
            fun costs() = simulation.executeConsole("titlemanager", "diagnostics").sender.let { sender ->
                generateSequence { sender.nextMessage() }.filter { it.startsWith("External lookup ") }.toList()
            }
            api.sidebars.show(join("Alice"), "Stats", listOf("%hud_rank% %{balance}"))
            advanceTo(23)
            val lines = costs()
            assertEquals(2, lines.size)
            for (provider in listOf("PlaceholderAPI hud", "Vault balance")) {
                val line = lines.single { provider in it }
                assertTrue("2 calls" in line && "max" in line && "µs" in line)
                assertTrue("Guide" !in line && "Alice" !in line)
            }
            reload(mapOf("advanced.yml" to "usingConfig: false"))
            assertEquals(emptyList(), costs())
        }
    }

    @Test
    fun `a faster override cannot be starved by the display debounce`() {
        val files = mapOf(
            "placeholder.yml" to "refreshIntervalsMilliseconds:\n  '%hud_rank%': 100",
            "scoreboard.yml" to "updateIntervalMilliseconds: 200",
        )
        val initial = IntegrationResponses(ranks = mapOf("Alice" to "Guide"))
        val trace = withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder, integrations = initial) {
                api.sidebars.show(join("Alice"), "%hud_rank%", emptyList())
                advanceTo(1)
                assertEquals("Guide", client("Alice").sidebar!!.title)
                integrations(IntegrationResponses(ranks = mapOf("Alice" to "Owner")))
                advanceTo(4)
                assertEquals("Owner", client("Alice").sidebar!!.title)
                advanceTo(10)
            }
        }
        assertEquals(6, trace.work().lookups)
    }

    @Test
    fun `the same animated row checks each provider at the configured cost`() {
        val initial = IntegrationResponses(mapOf("Alice" to 15.0), mapOf("Alice" to "Guide"))
        for ((interval, checks) in listOf(null to 6, 500 to 10, 2000 to 4)) {
            val files = mutableMapOf(
                "animations/status.txt" to
                    "[0;4;0]A %hud_rank% %{balance}\n[0;4;0]B %hud_rank% %{money}",
            )
            if (interval != null) {
                files["placeholder.yml"] =
                    "refreshIntervalsMilliseconds:\n  '%hud_rank%': $interval\n  '%{balance}': $interval"
            }
            val trace = withScenarioFiles(files) { folder ->
                scenario("1.20.4", folder, integrations = initial) {
                    api.sidebars.show(join("Alice"), "Stats", listOf("\${status}"))
                    fun row() = client("Alice").sidebar!!.rows.single().text
                    advanceTo(2)
                    assertEquals("A Guide 15", row())
                    advanceTo(6)
                    assertEquals("B Guide 15", row())
                    advanceTo(43)
                    assertEquals("A Guide 15", row())
                }
            }
            assertEquals(checks, trace.work().lookups)
        }
    }

    @Test
    fun `a display name in an API Player list stays literal across provider and name changes`() {
        val trace = scenario("1.20.4", integrations = IntegrationResponses(ranks = mapOf("Alice" to "Guide"))) {
            val alice = join("Alice")
            api.playerLists.show(alice, "%{nick} %{safe-online}", "%{username}")
            fun header() = client("Alice").apply { playerListOpen = true }.playerList!!.header
            advanceTo(4)
            assertEquals("Alice 1", header())
            updatePlayer("Alice", displayName = "%hud_rank%")
            advanceTo(24)
            assertEquals("%hud_rank% 1", header())
            integrations(IntegrationResponses(ranks = mapOf("Alice" to "Owner")))
            advanceTo(44)
            assertEquals("%hud_rank% 1", header())
            updatePlayer("Alice", displayName = "Ace")
            advanceTo(64)
            assertEquals("Ace 1", header())
            advanceTo(125)
            assertEquals(0, placeholderRequests)
        }
        assertEquals(HudWork(lookups = 1), trace.work(25L..44))
        assertEquals(HudWork(lookups = 3), trace.work(65L..125))
    }

    @Test
    fun `a repeated token refreshes once across its Sidebar fields and leaves literals intact`() {
        val trace = scenario("1.20.4", integrations = IntegrationResponses(ranks = mapOf("Alice" to "Guide"))) {
            val alice = join("Alice")
            api.sidebars.show(alice, "%{name} %hud_rank%", listOf("%hud_rank%", "[%hud_rank%] %hud_rank%!"))
            advanceTo(1)
            fun state() = client("Alice").sidebar!!.let { sidebar ->
                listOf(sidebar.title) + sidebar.rows.map { it.text }
            }
            assertEquals(listOf("Alice Guide", "[Guide] Guide!", "Guide"), state())
            integrations(IntegrationResponses(ranks = mapOf("Alice" to "Owner")))
            advanceTo(20)
            assertEquals(listOf("Alice Guide", "[Guide] Guide!", "Guide"), state())
            advanceTo(21)
            assertEquals(listOf("Alice Owner", "[Owner] Owner!", "Owner"), state())
            advanceTo(43)
        }
        assertEquals(1, trace.work(2L..21).lookups)
        assertEquals(1, trace.work(22L..43).lookups)
        assertEquals(0, trace.work(22L..43).packets)
    }

    @Test
    fun `coincident periodic requests share one sample but new sessions always read fresh values`() {
        fun ranks(rank: String) = IntegrationResponses(ranks = mapOf("Alice" to rank))
        val trace = scenario("1.20.4", integrations = ranks("Guide")) {
            val alice = join("Alice")
            api.sidebars.show(alice, "%{name} %hud_rank%", listOf("%hud_rank%"))
            api.playerLists.show(alice, "%{name} %hud_rank%", "")
            advanceTo(2)
            integrations(ranks("Owner"))
            advanceTo(21)
            fun header() = client("Alice").apply { playerListOpen = true }.playerList!!.header
            assertEquals("Alice Owner", header())
            assertEquals("Alice Owner", client("Alice").sidebar!!.title)
            assertEquals("Owner", client("Alice").sidebar!!.rows.single().text)
            integrations(ranks("Staff"))
            api.playerLists.show(alice, "%{name} %hud_rank%", "")
            advanceTo(22)
            assertEquals("Alice Staff", header())
            assertEquals("Alice Owner", client("Alice").sidebar!!.title)
        }
        assertEquals(1, trace.work(3L..20).lookups)
    }
}
