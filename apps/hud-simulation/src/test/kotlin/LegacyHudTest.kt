package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertEquals

class LegacyHudTest {
    @Test
    fun `every direct revision through 1_11 automatically delivers Hello with the matching build`() {
        val supported = releases.filter { it.protocol < 335 }.mapNotNull { it.revision }.toSet()
        val verified = titleTargets.filter { it.release.protocol < 335 }
        assertEquals(supported, verified.map { it.release.revision }.toSet(), "Missing legacy HUD revisions")
        verified.forEach { runTitle(it.version, "Hello").assertHello() }
    }
}
