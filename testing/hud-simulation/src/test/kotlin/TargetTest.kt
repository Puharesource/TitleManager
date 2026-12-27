package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TargetTest {
    @Test
    fun `every automatic and forced route delivers Hello to the matching client`() {
        for (target in titleTargets) {
            for (override in listOf(null) + target.adapters) {
                val route = override ?: target.automatic
                val context = "${target.version} ${override ?: "automatic ($route)"} showTitle(Hello)"
                val trace = runTitle(target.version, "Hello", override)
                assertEquals(route, trace.adapter, context)
                trace.assertHello()
            }
        }
    }

    @Test
    fun `each Paper override sends direct title bytes and returning to automatic restores API conversion`() {
        for ((version, direct, mismatch) in listOf(
            Triple("1.20.2", "nms-v1_20_R2", "nms-v1_20_R3"),
            Triple("1.20.4", "nms-v1_20_R3", "nms-v1_20_R2"),
        )) {
            assertFailsWith<IllegalArgumentException> { runTitle(version, "Hello", mismatch) }
            val forced = runTitle(version, "Hello", direct)
            assertEquals(direct, forced.adapter)
            forced.assertHello()
            val automatic = runTitle(version, "Hello")
            assertEquals("bukkit-api", automatic.adapter)
            automatic.assertHello()
        }
    }
}
