import com.sun.net.httpserver.HttpServer
import dev.tarkan.titlemanager.bukkit.update.ReleaseIndexClient
import java.io.IOException
import java.net.InetSocketAddress
import java.net.URI
import java.net.http.HttpTimeoutException
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFailsWith

class ReleaseIndexClientTest {
    @Test
    fun `a response that stalls after its headers times out and an unavailable index fails closed`() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val release = CountDownLatch(1)
        server.createContext("/stall") { request ->
            request.use {
                it.sendResponseHeaders(200, 2)
                it.responseBody.write('['.code)
                it.responseBody.flush()
                release.await(3, TimeUnit.SECONDS)
                it.responseBody.write(']'.code)
            }
        }
        server.createContext("/unavailable") { request -> request.use { it.sendResponseHeaders(503, -1) } }
        server.createContext("/large") { request ->
            request.use {
                it.sendResponseHeaders(200, 0)
                it.responseBody.write(ByteArray(4 * 1024 * 1024 + 1))
            }
        }
        server.start()
        try {
            val root = URI("http://127.0.0.1:${server.address.port}/")
            val slow = ReleaseIndexClient(root.resolve("stall"), Duration.ofMillis(300))
            assertFailsWith<HttpTimeoutException> { slow.releases() }
            release.countDown()
            val oversized = ReleaseIndexClient(root.resolve("large"))
            assertFailsWith<IOException> { oversized.releases() }
            val unavailable = ReleaseIndexClient(root.resolve("unavailable"))
            assertContains(assertFailsWith<IOException> { unavailable.releases() }.message.orEmpty(), "503")
        } finally {
            release.countDown()
            server.stop(0)
        }
    }
}
