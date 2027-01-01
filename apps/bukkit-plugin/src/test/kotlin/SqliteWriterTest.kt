import dev.tarkan.titlemanager.bukkit.storage.SaveDiagnostics
import dev.tarkan.titlemanager.bukkit.storage.SqliteWriter
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SqliteWriterTest {
    @Test
    fun `a blocked worker collapses ten thousand changes to one final balance per player before close`(@TempDir folder: File) {
        val started = CountDownLatch(1)
        val unblock = CountDownLatch(1)
        val batches = mutableListOf<Map<Int, Int>>()
        val errors = mutableListOf<Exception>()
        val caller = Thread.currentThread()
        val saves = SaveDiagnostics()
        SqliteWriter<Int, Int>(folder, {}, errors::add, saves.countdowns) { batch ->
            check(Thread.currentThread() !== caller)
            batches += batch
            started.countDown()
            check(unblock.await(5, TimeUnit.SECONDS))
        }.use { writer ->
            try {
                writer.save(0, 100)
                assertTrue(started.await(5, TimeUnit.SECONDS))
                repeat(100) { tick ->
                    repeat(100) { player -> writer.save(player, 99 - tick) }
                }
            } finally {
                unblock.countDown()
            }
        }
        assertEquals(emptyList(), errors)
        assertEquals("accepted=10001, committed=101, failed=0", saves.snapshot().detail)
        assertEquals(listOf(mapOf(0 to 100), (0..99).associateWith { 0 }), batches)
    }
}
