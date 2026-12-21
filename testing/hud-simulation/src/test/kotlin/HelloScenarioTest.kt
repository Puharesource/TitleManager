package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertEquals

// Keep the required cases independent of both the target registry and the reference inventory.
class HelloScenarioTest {
    @Test
    fun hello_1_8_8() = verifyAutomatic("1.8.8", "legacy-direct-nms-v1_8_R3")

    @Test
    fun hello_1_20_4() = verifyAutomatic("1.20.4", "bukkit-api")

    private fun verifyAutomatic(version: String, adapter: String) {
        val trace = runTitle(version, "Hello")
        val context = "$version ($adapter) showTitle(Hello) tick 1"
        assertEquals(version, trace.version, context)
        assertEquals(adapter, trace.adapter, context)
        trace.assertHello()
    }
}
