import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

class DisconnectTest {
    @Test
    fun `Soak keeps clients connected until Paper starts the requested disconnect tick`() {
        val requested = Path.of("phase.txt")
        val active = Path.of("active-phase.txt")
        Files.writeString(requested, "2-disconnect")
        Files.writeString(active, "2-reload-steady")
        var polls = 0

        verifyWorkload(emptyList(), "2-") {
            when (++polls) {
                1 -> Unit
                2 -> Files.writeString(active, "2-disconnect")
                else -> error("Clients stayed connected after acknowledgement")
            }
        }

        assertEquals("2-disconnect", Files.readString(active))
    }
}
