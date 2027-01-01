import java.io.DataInputStream
import java.util.jar.JarFile
import kotlin.test.Test
import kotlin.test.assertTrue

class PackagedCompatibilityTest {
    @Test
    fun `Paper can read every class in the plugin before enabling it`() {
        // Paper 1.20.2 uses ASM 9.5, which can read through Java 21 (class version 65).
        JarFile(System.getProperty("validator.jar")).use { jar ->
            for (entry in jar.entries()) {
                if (!entry.name.endsWith(".class")) continue
                DataInputStream(jar.getInputStream(entry)).use { input ->
                    input.skipNBytes(6)
                    val major = input.readUnsignedShort()
                    assertTrue(major <= 65, "${entry.name} has class version $major")
                }
            }
        }
    }
}
