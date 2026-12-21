package dev.tarkan.titlemanager.simulation

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.awt.Desktop
import java.io.File
import java.net.InetSocketAddress
import java.net.URI

fun main(args: Array<String>) {
    val directory = File(args[0])
    val session = if (args.size == 3 && args[1] == "packages") null else ViewerSession(args[1], File(args[3]))
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    val viewer = URI("http://127.0.0.1:${server.address.port}/")
    server.createContext("/") { exchange ->
        exchange.use {
            val path = it.requestURI.path
            when {
                it.requestHeaders.getFirst("Host") != viewer.authority -> it.sendResponseHeaders(403, -1)
                path == "/session" && session != null -> it.handleSession(viewer, session)
                path == "/preview" && session == null -> it.handleSession(viewer, null)
                it.requestMethod != "GET" -> it.sendResponseHeaders(405, -1)
                else -> it.staticFile(directory, path)
            }
        }
    }
    Runtime.getRuntime().addShutdownHook(Thread { server.stop(0) })
    server.start()
    println("Open $viewer")
    if (args[2].toBoolean() && Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
        Desktop.getDesktop().browse(viewer)
    }
}

private fun HttpExchange.staticFile(root: File, path: String) {
    val file = root.resolve(if (path == "/") "index.html" else path.removePrefix("/")).canonicalFile
    val type = when (file.extension) {
        "html" -> "text/html"
        "css" -> "text/css"
        "js" -> "text/javascript"
        "otf" -> "font/otf"
        "svg" -> "image/svg+xml"
        else -> null
    }
    if (type == null || !file.toPath().startsWith(root.canonicalFile.toPath()) || !file.isFile) {
        sendResponseHeaders(404, -1)
        return
    }
    respond(type, file.readBytes())
}

private fun HttpExchange.respond(type: String, data: ByteArray) {
    responseHeaders.set("Content-Type", type)
    responseHeaders.set("Cache-Control", "no-store")
    responseHeaders.set("Content-Security-Policy", "default-src 'self'; style-src 'self' 'unsafe-inline'; frame-ancestors 'none'")
    sendResponseHeaders(200, data.size.toLong())
    responseBody.write(data)
}

private fun HttpExchange.handleSession(viewer: URI, session: ViewerSession?) {
    if (requestMethod != "POST" || requestHeaders.getFirst("Origin") != "http://${viewer.authority}" ||
        requestHeaders.getFirst("Content-Type") != "application/json"
    ) {
        sendResponseHeaders(403, -1)
        return
    }

    val result = try {
        val body = requestBody.readNBytes(1_048_577)
        require(body.size <= 1_048_576) { "Request too large" }
        if (session == null) {
            respond("application/json", isolatedPreview(body))
            return
        }
        session.submit(Json.parseToJsonElement(body.decodeToString()).jsonObject)
    } catch (error: AssertionError) {
        buildJsonObject { put("error", error.message ?: "Scenario failed") }
    } catch (error: Exception) {
        buildJsonObject { put("error", error.message ?: "Simulation failed") }
    }
    respond("application/json", result.toString().toByteArray())
}
