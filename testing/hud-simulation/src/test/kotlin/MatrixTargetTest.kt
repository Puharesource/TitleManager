package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilityStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeServerVersion
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeVersionModuleFactory
import dev.tarkan.titlemanager.bukkit.plugin.diagnostics.VersionModuleSelector
import org.mockbukkit.mockbukkit.MockBukkit
import java.util.ServiceLoader
import kotlin.test.Test
import kotlin.test.assertEquals

class MatrixTargetTest {
    @Test
    fun `every required delivery route has a matching target and independent reference`() {
        val required = listOf(
            "1.8", "1.8.3", "1.8.8", "1.9", "1.9.4", "1.10.2", "1.11.2", "1.12.2",
            "1.13", "1.13.2", "1.14.4", "1.15.2", "1.16.1", "1.16.3", "1.16.5", "1.17.1",
            "1.18.2", "1.19", "1.19.2", "1.19.3", "1.20.1", "1.20.2", "1.20.4", "1.21.1",
            "1.21.3", "1.21.4", "1.21.5", "1.21.9", "1.21.11", "26.1.2", "26.2", "26.3",
        )
        val available = titleTargets.map { it.version }
        assertEquals(required.sorted(), available.sorted(), "Missing HUD targets: ${required - available.toSet()}")
        for (target in titleTargets) {
            val references = helloReferences.filter { it.version == target.version }
            assertEquals(references.map { it.adapter }.sorted(), target.adapters.sorted(), target.version)
        }
        val packaged = ServiceLoader.load(RuntimeVersionModuleFactory::class.java).map { it.id }
        val exercised = titleTargets.flatMap { it.adapters }
        assertEquals(emptyList(), packaged - exercised.toSet(), "Packaged adapters without delivery cases")
    }

    @Test
    fun `API fallbacks without direct modules preserve the documented displays and Title timing`() {
        val server = MockBukkit.mock()
        try {
            val fallback = VersionModuleSelector()
            for (release in releases) {
                val runtime = RuntimeServerVersion(release.version, release.version, null, release.revision)
                val api = fallback.select(server, runtime)
                fun available(feature: String) = api.capabilities.single { it.name == feature }.status == RuntimeCapabilityStatus.AVAILABLE
                assertEquals(true, available(RuntimeCapability.TITLES), release.version)
                assertEquals(true, available(RuntimeCapability.SIDEBAR), release.version)
                // Timed Titles and Actionbars start at 1.12. The complete API path starts at 1.16.2.
                assertEquals(release.protocol >= 335, api.supportsTitleTiming, release.version)
                assertEquals(release.protocol >= 335, available(RuntimeCapability.ACTIONBAR), release.version)
                assertEquals(release.protocol >= 751, available(RuntimeCapability.PLAYER_LIST), release.version)
            }
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `every advertised release selects its expected route with the packaged factories`() {
        val server = MockBukkit.mock()
        try {
            val selector = VersionModuleSelector.fromServiceLoader()
            val factories = ServiceLoader.load(RuntimeVersionModuleFactory::class.java).toList()
            assertEquals(75, releases.map { it.version }.distinct().size)
            assertEquals(factories.map { it.id }.toSet(), releases.mapNotNull { it.direct }.toSet())
            for (release in releases) {
                val runtime = RuntimeServerVersion(release.version, release.version, null, release.revision)
                assertEquals(listOfNotNull(release.direct), factories.filter { it.isCompatible(runtime) }.map { it.id }, release.version)
                assertEquals(release.automatic, selector.select(server, runtime).id, release.version)
            }
            assertEquals("v1_16_R3", releases.single { it.version == "1.16.5" }.revision)
            assertEquals("legacy-spigot-api", releases.single { it.version == "1.16.5" }.automatic)
        } finally {
            MockBukkit.unmock()
        }
    }
}
