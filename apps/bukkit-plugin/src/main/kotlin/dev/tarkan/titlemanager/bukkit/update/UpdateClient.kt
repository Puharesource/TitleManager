package dev.tarkan.titlemanager.bukkit.update

import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse.BodySubscriber
import java.net.http.HttpResponse.BodySubscribers
import java.net.http.HttpTimeoutException
import java.nio.ByteBuffer
import java.time.Duration
import java.util.concurrent.ExecutionException
import java.util.concurrent.Flow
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
        val request = HttpRequest.newBuilder(endpoint).timeout(timeout).build()
        val client = HttpClient.newBuilder().connectTimeout(timeout).build()
        val body = IndexBody()
        val pending = client.sendAsync(request) { body }
        try {
            // The timeout covers the body even if the server sent headers immediately.
            val response = pending.get(timeout.toMillis(), TimeUnit.MILLISECONDS)
            if (response.statusCode() != 200) throw IOException("Release index returned HTTP ${response.statusCode()}")
            return response.body()
        } catch (failure: TimeoutException) {
            throw releaseTimeout(failure)
        } catch (failure: ExecutionException) {
            if (failure.cause is HttpTimeoutException) throw releaseTimeout(failure)
            throw IOException("Cannot read the release index", failure)
        } finally {
            // Java 11 does not propagate future cancellation to the HTTP exchange.
            body.cancel()
            pending.cancel(true)
            (client as? AutoCloseable)?.close()
        }
    }

    private fun releaseTimeout(failure: Exception) = HttpTimeoutException("Release index timed out").apply { initCause(failure) }
}

// BodyHandlers.limiting is unavailable on older Java versions. Enforce the same limit
// on actual bytes, including chunked responses with no Content-Length.
private class IndexBody(
    private val delegate: BodySubscriber<String> = BodySubscribers.ofString(Charsets.UTF_8),
) : BodySubscriber<String> by delegate {
    private var subscription: Flow.Subscription? = null
    private var cancelled = false
    private var remaining = 4L * 1024 * 1024

    @Synchronized
    override fun onSubscribe(subscription: Flow.Subscription) {
        if (cancelled) return subscription.cancel()
        this.subscription = subscription
        delegate.onSubscribe(subscription)
    }

    @Synchronized
    fun cancel() {
        cancelled = true
        subscription?.cancel()
        subscription = null
    }

    override fun onNext(item: List<ByteBuffer>) {
        remaining -= item.sumOf { it.remaining().toLong() }
        if (remaining < 0) {
            cancel()
            delegate.onError(IOException("Release index exceeds 4 MiB"))
        } else {
            delegate.onNext(item)
        }
    }
}
