import java.util.zip.ZipFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class SnapshotBuildTest {
    @Test
    fun `packaged snapshots identify their immutable main revision sequence`() {
        val version = System.getProperty("titleManagerVersion")
        val tag = System.getenv("TITLEMANAGER_RELEASE_TAG")
        val published = version.endsWith("-SNAPSHOT") && tag?.startsWith("snapshot-") == true
        val expected = if (published) {
            val git = ProcessBuilder("git", "rev-list", "--count", "HEAD").start()
            val count = git.inputStream.bufferedReader().use { it.readText().trim() }
            assertEquals(0, git.waitFor())
            count
        } else {
            ""
        }

        ZipFile(System.getProperty("validator.jar")).use { zip ->
            val resource = assertNotNull(zip.getEntry("titlemanager-snapshot-sequence.txt"))
            assertEquals(expected, zip.getInputStream(resource).bufferedReader().use { it.readText().trim() })
        }
    }
}
