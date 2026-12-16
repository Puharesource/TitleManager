package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertEquals

class LegacyMixedHudTest {
    @Test
    fun `every Spigot revision from 1_12 to 1_16 delivers the timed title through its selected adapter`() {
        val supported = releases.filter { it.protocol in 335..754 }.mapNotNull { it.revision }.toSet()
        val verified = titleTargets.filter { it.release.protocol in 335..754 }
        assertEquals(supported, verified.map { it.release.revision }.toSet(), "Missing mixed HUD revisions")
        verified.forEach { runTitle(it.version, "Hello").assertHello() }
    }
}
