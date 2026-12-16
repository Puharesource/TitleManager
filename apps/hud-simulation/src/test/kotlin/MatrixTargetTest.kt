package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeServerVersion
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeVersionModuleFactory
import dev.tarkan.titlemanager.bukkit.diagnostics.VersionModuleSelector
import org.mockbukkit.mockbukkit.MockBukkit
import java.util.ServiceLoader
import kotlin.test.Test
import kotlin.test.assertEquals

class MatrixTargetTest {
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
