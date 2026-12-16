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
                val reference = checkNotNull(helloReferences.singleOrNull { it.version == target.version && it.adapter == route }) {
                    "$context missing or ambiguous reference"
                }
                assertEquals(reference.build, System.getProperty("hud.build.${target.version}"), context)
                assertEquals(target.release.protocol, reference.protocol, context)
                assertEquals(target.release.titleFormat, reference.format, context)
                val trace = runTitle(target.version, "Hello", override)
                assertEquals(route, trace.adapter, context)
                assertEquals(reference.packets, trace.packets.map { it.id.toString(16) + it.payload.toHexString() }, context)
                assertEquals("Hello", trace.client("Alice").title, context)
            }
        }
    }

    @Test
    fun `a different NMS revision cannot silently fall back to Bukkit`() {
        assertFailsWith<IllegalArgumentException> { runTitle("1.20.4", "Hello", "nms-v1_20_R2") }
        assertEquals("bukkit-api", runTitle("1.20.4", "Hello").adapter)
    }
}
