package dev.tarkan.titlemanager.bukkit.update

import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse.BodyHandlers
import java.net.http.HttpTimeoutException
import java.time.Duration
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

fun interface UpdateClient {
    fun releases(): String
}

internal class ReleaseIndexClient(
    private val endpoint: URI = URI("https://repo.tarkan.dev/releases.json"),
    private val timeout: Duration = Duration.ofSeconds(5),
) : UpdateClient {
    override fun releases(): String {
        val request = HttpRequest.newBuilder(endpoint).build()
        val client = HttpClient.newBuilder().connectTimeout(timeout).build()
        try {
            // HttpRequest.timeout on Java 25 stops at the headers. Bound the entire body too.
            val body = BodyHandlers.limiting(BodyHandlers.ofString(), 4L * 1024 * 1024)
            val response = client.sendAsync(request, body).get(timeout.toMillis(), TimeUnit.MILLISECONDS)
            if (response.statusCode() != 200) throw IOException("Release index returned HTTP ${response.statusCode()}")
            return response.body()
        } catch (failure: TimeoutException) {
            throw HttpTimeoutException("Release index timed out").apply { initCause(failure) }
        } catch (failure: ExecutionException) {
            throw IOException("Cannot read the release index", failure)
        } finally {
            client.shutdownNow()
        }
    }
}
