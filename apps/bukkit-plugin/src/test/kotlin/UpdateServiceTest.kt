import dev.tarkan.titlemanager.bukkit.configuration.ReleaseTrack
import dev.tarkan.titlemanager.bukkit.update.SemanticVersion
import dev.tarkan.titlemanager.bukkit.update.latestRelease
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UpdateServiceTest {
    @Test
    fun `malformed or inconsistent index data cannot announce an update`() {
        assertFailsWith<IOException> { latestRelease("<html>502</html>", ReleaseTrack.STABLE, "3.0.0", null) }
        val invalid = """[{"version":"5.0.0-beta.3","track":"stable"},{"version":"4.0.0+invalid text","track":"stable"}]"""
        assertEquals(null, latestRelease(invalid, ReleaseTrack.STABLE, "3.0.0", null))
    }

    @Test
    fun `selection includes every more stable track regardless of installed version`() {
        val tracks = listOf(ReleaseTrack.STABLE, ReleaseTrack.BETA, ReleaseTrack.ALPHA, ReleaseTrack.SNAPSHOT)
        val candidates = listOf(
            """[{"version":"4.0.0","track":"stable"}]""",
            """[{"version":"4.0.0-beta.2","track":"beta"}]""",
            """[{"version":"4.0.0-alpha.1","track":"alpha"}]""",
            """[{"version":"4.0.0-SNAPSHOT","track":"snapshot","sequence":42}]""",
        )
        for (installed in listOf("3.0.0", "3.0.0-beta.1", "3.0.0-alpha.1", "3.0.0-SNAPSHOT")) {
            for ((choice, track) in tracks.withIndex()) {
                for ((rank, candidate) in candidates.withIndex()) {
                    assertEquals(rank <= choice, latestRelease(candidate, track, installed, null)?.available == true, "$track on $installed with $candidate")
                }
            }
        }
    }

    @Test
    fun `semantic versions order stable releases after prereleases`() {
        assertTrue(SemanticVersion.parse("3.0.0")!! > SemanticVersion.parse("3.0.0-alpha")!!)
        assertFalse(SemanticVersion.parse("3.0.0-alpha")!! > SemanticVersion.parse("3.0.0")!!)
    }

    @Test
    fun `semantic versions order prerelease identifiers by SemVer precedence`() {
        assertTrue(SemanticVersion.parse("3.0.0-alpha.1")!! > SemanticVersion.parse("3.0.0-alpha")!!)
        assertTrue(SemanticVersion.parse("3.0.0-alpha.2")!! > SemanticVersion.parse("3.0.0-alpha.1")!!)
        assertTrue(SemanticVersion.parse("3.0.0-beta")!! > SemanticVersion.parse("3.0.0-alpha.2")!!)
        assertTrue(SemanticVersion.parse("3.0.1-alpha")!! > SemanticVersion.parse("3.0.0")!!)
    }

    @Test
    fun `semantic versions ignore build metadata and optional v prefix`() {
        assertFalse(SemanticVersion.parse("v3.0.0+build.5")!! > SemanticVersion.parse("3.0.0+build.1")!!)
        assertFalse(SemanticVersion.parse("3.0.0+build.1")!! > SemanticVersion.parse("v3.0.0+build.5")!!)
    }

    @Test
    fun `only positive snapshot sequences order builds of the same version`() {
        fun newer(sequence: Long?, installed: Long?, current: String = "3.0.0-SNAPSHOT"): Boolean {
            val json = """[{"version":"3.0.0-SNAPSHOT","track":"snapshot","tag":"snapshot-fedcba0","sequence":$sequence}]"""
            return latestRelease(json, ReleaseTrack.SNAPSHOT, current, installed)?.available == true
        }

        assertFalse(newer(101, null, "3.0.0-SNAPSHOT+1234567"))
        assertFalse(newer(101, null))
        assertFalse(newer(101, 0))
        assertFalse(newer(99, 100))
        assertFalse(newer(100, 100))
        assertFalse(newer(null, 99))
        assertFalse(newer(0, 99))
        assertTrue(newer(100, 99))
        assertTrue(newer(100, null, "2.0.0"))
        assertFalse(newer(100, null, "3.0.0-alpha.1"))
        assertFalse(newer(100, null, "3.0.0"))
    }
}
