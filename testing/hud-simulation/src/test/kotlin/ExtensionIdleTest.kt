package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertEquals

class ExtensionIdleTest {
    @Test
    fun `a missing provider cannot schedule animation or balance work for a static Sidebar`() {
        val inputs = mapOf(
            "advanced.yml" to "usingConfig: true",
            "sidebar.yml" to """
                title: Shop
                rows: [Offers]
                extensions:
                  shop:wave:
                    title: '${'$'}{absent}'
                    rows: ['%{balance}']
            """.trimIndent(),
        )
        val trace = withScenarioFiles(inputs) { folder ->
            scenario("1.20.4", folder) {
                join("Alice")
                advanceTo(5)
                assertEquals("Shop", client("Alice").sidebar!!.title)
                advanceTo(200)
                assertEquals("Offers", client("Alice").sidebar!!.rows.single().text)
            }
        }
        assertEquals(0, trace.work(0L..5, display = Display.SIDEBAR).lookups)
        assertEquals(HudWork(), trace.work(6L..200, display = Display.SIDEBAR))
    }
}
