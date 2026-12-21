/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.tracker

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.Executors

/**
 * AcciDetect test tracking: receives status and events from the test app and shows them in a web
 * app (map, timeline, reasons).
 *
 * FOR TESTS ONLY. Not part of the core and not an alerting service.
 *
 * Storage: one file per device (<data>/<device>.ndjson), one JSON line per record, exactly as the
 * app sends them. The server only checks size and form; the web app does the evaluation.
 * The API parameters (geraet = device, ab = from line) are German identifiers of the format.
 *
 * Access: the device ID is the key. The test app creates a random ID of at least 16 characters;
 * whoever knows it can send and read the data of this one device. The token is only needed for
 * the device list and for short device names (e.g. from tools-replay).
 */
private const val USAGE = """
AcciDetect Tracker – test tracking for the Android test app.

Usage:
  accidetect-tracker [--port 8080] [--data ./tracking-data] [--token secret]

Without --token a random admin token is generated and shown. It is only needed for the\ndevice list and for short device names; the app and the map work with the device ID alone.
(--daten and --hilfe still work as aliases of --data and --help.)
"""

private val DEVICE_NAME = Regex("^[A-Za-z0-9._-]{1,64}$")
private val DEVICE_ID = Regex("^[A-Za-z0-9_-]{16,64}$")
private const val MAX_UPLOAD_BYTES = 4 * 1024 * 1024

fun main(args: Array<String>) {
    if ("--help" in args || "--hilfe" in args || "-h" in args) { println(USAGE.trimIndent()); return }
    var port = 8080
    var dataDir = File("tracking-data")
    var token: String? = null
    var i = 0
    while (i < args.size) {
        when (args[i]) {
            "--port" -> port = args[++i].toInt()
            "--data", "--daten" -> dataDir = File(args[++i])
            "--token" -> token = args[++i]
            else -> { println(USAGE.trimIndent()); return }
        }
        i++
    }
    val secret = token ?: ByteArray(12).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    dataDir.mkdirs()

    val server = HttpServer.create(InetSocketAddress(port), 0)
    server.executor = Executors.newFixedThreadPool(4)
    val store = Store(dataDir)

    server.createContext("/") { ex -> handle(ex) { route(ex, store, secret) } }
    server.start()
    println("AcciDetect Tracker running at http://localhost:$port")
    println("Data: ${dataDir.absolutePath}")
    println("Admin token: $secret")
}

private fun handle(ex: HttpExchange, block: () -> Unit) {
    try {
        block()
    } catch (e: Exception) {
        runCatching { send(ex, 500, "text/plain", "Error: ${e.message}") }
    } finally {
        ex.close()
    }
}

private fun route(ex: HttpExchange, store: Store, secret: String) {
    val path = ex.requestURI.path
    val query = parseQuery(ex.requestURI.rawQuery)
    when {
        ex.requestMethod == "GET" && (path == "/" || path == "/index.html") -> sendResource(ex, "web/index.html", "text/html")
        ex.requestMethod == "GET" && path == "/app.js" -> sendResource(ex, "web/app.js", "text/javascript")
        ex.requestMethod == "GET" && path == "/style.css" -> sendResource(ex, "web/style.css", "text/css")
        path.startsWith("/api/") -> api(ex, path, query, store, authorized(ex, secret))
        else -> send(ex, 404, "text/plain", "Not found")
    }
}

private fun api(ex: HttpExchange, path: String, query: Map<String, String>, store: Store, admin: Boolean) {
    val pattern = if (admin) DEVICE_NAME else DEVICE_ID
    when {
        ex.requestMethod == "POST" && path == "/api/v1/upload" -> {
            val device = query["geraet"]?.takeIf { pattern.matches(it) }
                ?: return send(ex, 400, "text/plain", "Parameter geraet (device ID) missing or invalid")
            val bytes = ex.requestBody.readNBytes(MAX_UPLOAD_BYTES + 1)
            if (bytes.size > MAX_UPLOAD_BYTES) return send(ex, 413, "text/plain", "Too large")
            val lines = bytes.toString(Charsets.UTF_8).lines().map { it.trim() }.filter { it.isNotEmpty() }
            val bad = lines.count { !(it.startsWith("{") && it.endsWith("}")) }
            if (bad > 0) return send(ex, 400, "text/plain", "$bad lines are not a JSON object")
            store.append(device, lines)
            send(ex, 200, "application/json", """{"angenommen":${lines.size}}""")
        }
        // The human check of the hosted PHP version is not needed for a local tracker.
        ex.requestMethod == "GET" && path == "/api/v1/challenge" -> send(ex, 200, "application/json", """{"required":false}""")
        ex.requestMethod == "POST" && path == "/api/v1/ack" -> {
            val device = query["geraet"]?.takeIf { pattern.matches(it) }
            val contact = query["kontakt"]?.toIntOrNull()?.takeIf { it in 1..9 }
            if (device == null || contact == null) return send(ex, 400, "text/plain", "Parameters geraet or kontakt invalid")
            store.append(device, listOf("""{"geraet":"$device","typ":"quittung","t":${System.currentTimeMillis()},"kontakt":${contact - 1},""" +
                """"text":"Contact $contact confirmed on the map: tries to reach the pilot and sends help if that fails"}"""))
            send(ex, 200, "application/json", """{"ok":true}""")
        }
        // what3words needs an API key; only the hosted PHP version offers it.
        ex.requestMethod == "GET" && path == "/api/v1/w3w" -> send(ex, 404, "text/plain", "what3words not available")
        ex.requestMethod == "GET" && path == "/api/v1/acks" -> {
            val device = query["geraet"]?.takeIf { pattern.matches(it) }
                ?: return send(ex, 400, "text/plain", "Parameter geraet (device ID) missing or invalid")
            // A confirmation of an earlier alarm must not confirm a new one: only those since the last restart.
            val lines = store.read(device, 0).lines()
            val restart = lines.filter { "\"typ\":\"neustart\"" in it }.maxOfOrNull(::lineTime) ?: 0
            send(ex, 200, "application/x-ndjson",
                lines.filter { "\"typ\":\"quittung\"" in it && lineTime(it) > restart }.joinToString("\n"))
        }
        ex.requestMethod == "GET" && path == "/api/v1/geraete" ->
            if (admin) send(ex, 200, "application/json", store.devicesJson())
            else send(ex, 401, "text/plain", "Admin token missing or wrong")
        ex.requestMethod == "GET" && path == "/api/v1/log" -> {
            val device = query["geraet"]?.takeIf { pattern.matches(it) }
                ?: return send(ex, 400, "text/plain", "Parameter geraet (device ID) missing or invalid")
            val from = query["ab"]?.toIntOrNull() ?: 0
            send(ex, 200, "application/x-ndjson", store.read(device, from))
        }
        ex.requestMethod == "DELETE" && path == "/api/v1/log" -> {
            val device = query["geraet"]?.takeIf { pattern.matches(it) }
                ?: return send(ex, 400, "text/plain", "Parameter geraet (device ID) missing or invalid")
            store.archive(device)
            send(ex, 200, "application/json", """{"archiviert":true}""")
        }
        else -> send(ex, 404, "text/plain", "Not found")
    }
}

private fun lineTime(line: String): Long = Regex("\"t\":(\\d+)").find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0

private fun authorized(ex: HttpExchange, secret: String): Boolean {
    val header = ex.requestHeaders.getFirst("Authorization") ?: return false
    val given = header.removePrefix("Bearer ").trim()
    return MessageDigest.isEqual(given.toByteArray(), secret.toByteArray())
}

private fun parseQuery(raw: String?): Map<String, String> =
    raw.orEmpty().split("&").filter { it.contains("=") }.associate {
        val (k, v) = it.split("=", limit = 2)
        URLDecoder.decode(k, Charsets.UTF_8) to URLDecoder.decode(v, Charsets.UTF_8)
    }

private fun sendResource(ex: HttpExchange, name: String, type: String) {
    val bytes = object {}.javaClass.classLoader.getResourceAsStream(name)?.readBytes()
        ?: return send(ex, 404, "text/plain", "Not found")
    send(ex, 200, type, bytes)
}

private fun send(ex: HttpExchange, status: Int, type: String, body: String) = send(ex, status, type, body.toByteArray())

private fun send(ex: HttpExchange, status: Int, type: String, body: ByteArray) {
    ex.responseHeaders.set("Content-Type", "$type; charset=utf-8")
    ex.responseHeaders.set("Cache-Control", "no-store")
    ex.responseHeaders.set("X-Content-Type-Options", "nosniff")
    ex.sendResponseHeaders(status, if (body.isEmpty()) -1 else body.size.toLong())
    if (body.isNotEmpty()) ex.responseBody.use { it.write(body) }
}

/** Storage: one NDJSON file per device. Access is synchronised. */
private class Store(private val dir: File) {
    private fun file(device: String) = File(dir, "$device.ndjson")

    @Synchronized
    fun append(device: String, lines: List<String>) {
        file(device).appendText(lines.joinToString("\n", postfix = "\n"), Charsets.UTF_8)
    }

    @Synchronized
    fun read(device: String, from: Int): String {
        val f = file(device)
        if (!f.exists()) return ""
        return f.readLines(Charsets.UTF_8).drop(from).joinToString("\n")
    }

    @Synchronized
    fun archive(device: String) {
        val f = file(device)
        if (f.exists()) f.renameTo(File(dir, "$device.${System.currentTimeMillis()}.archiv"))
    }

    @Synchronized
    fun devicesJson(): String = dir.listFiles { f -> f.name.endsWith(".ndjson") }.orEmpty()
        .sortedByDescending { it.lastModified() }
        .joinToString(",", "[", "]") {
            val name = it.name.removeSuffix(".ndjson")
            """{"geraet":"$name","geaendert":${it.lastModified()},"bytes":${it.length()}}"""
        }
}
