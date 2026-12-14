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
 * AcciDetect Test-Tracking: nimmt Status und Ereignisse der Test-App entgegen und zeigt sie in einer
 * Web-App (Karte, Zeitleiste, Begründungen).
 *
 * NUR FÜR TESTS. Kein Bestandteil des Kerns und kein Alarmierungsdienst.
 *
 * Speicherung: eine Datei pro Gerät (data/<gerät>.ndjson), eine JSON-Zeile pro Datensatz, so wie
 * die App sie sendet. Der Server prüft nur Grösse und Form, die Auswertung macht die Web-App.
 */
private const val USAGE = """
AcciDetect Tracker – Test-Tracking für die Android-Test-App.

Verwendung:
  accidetect-tracker [--port 8080] [--daten ./tracking-daten] [--token geheim]

Ohne --token wird ein zufälliger Token erzeugt und angezeigt. App und Web-App brauchen ihn.
"""

private val DEVICE_NAME = Regex("^[A-Za-z0-9._-]{1,64}$")
private const val MAX_UPLOAD_BYTES = 4 * 1024 * 1024

fun main(args: Array<String>) {
    if ("--hilfe" in args || "-h" in args) { println(USAGE.trimIndent()); return }
    var port = 8080
    var dataDir = File("tracking-daten")
    var token: String? = null
    var i = 0
    while (i < args.size) {
        when (args[i]) {
            "--port" -> port = args[++i].toInt()
            "--daten" -> dataDir = File(args[++i])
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
    println("AcciDetect Tracker läuft auf http://localhost:$port")
    println("Daten: ${dataDir.absolutePath}")
    println("Token: $secret")
}

private fun handle(ex: HttpExchange, block: () -> Unit) {
    try {
        block()
    } catch (e: Exception) {
        runCatching { send(ex, 500, "text/plain", "Fehler: ${e.message}") }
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
        path.startsWith("/api/") -> {
            if (!authorized(ex, secret)) return send(ex, 401, "text/plain", "Token fehlt oder ist falsch")
            api(ex, path, query, store)
        }
        else -> send(ex, 404, "text/plain", "Nicht gefunden")
    }
}

private fun api(ex: HttpExchange, path: String, query: Map<String, String>, store: Store) {
    when {
        ex.requestMethod == "POST" && path == "/api/v1/upload" -> {
            val device = query["geraet"]?.takeIf { DEVICE_NAME.matches(it) }
                ?: return send(ex, 400, "text/plain", "Parameter geraet fehlt oder ist ungültig")
            val bytes = ex.requestBody.readNBytes(MAX_UPLOAD_BYTES + 1)
            if (bytes.size > MAX_UPLOAD_BYTES) return send(ex, 413, "text/plain", "Zu gross")
            val lines = bytes.toString(Charsets.UTF_8).lines().map { it.trim() }.filter { it.isNotEmpty() }
            val bad = lines.count { !(it.startsWith("{") && it.endsWith("}")) }
            if (bad > 0) return send(ex, 400, "text/plain", "$bad Zeilen sind kein JSON-Objekt")
            store.append(device, lines)
            send(ex, 200, "application/json", """{"angenommen":${lines.size}}""")
        }
        ex.requestMethod == "GET" && path == "/api/v1/geraete" -> send(ex, 200, "application/json", store.devicesJson())
        ex.requestMethod == "GET" && path == "/api/v1/log" -> {
            val device = query["geraet"]?.takeIf { DEVICE_NAME.matches(it) }
                ?: return send(ex, 400, "text/plain", "Parameter geraet fehlt oder ist ungültig")
            val from = query["ab"]?.toIntOrNull() ?: 0
            send(ex, 200, "application/x-ndjson", store.read(device, from))
        }
        ex.requestMethod == "DELETE" && path == "/api/v1/log" -> {
            val device = query["geraet"]?.takeIf { DEVICE_NAME.matches(it) }
                ?: return send(ex, 400, "text/plain", "Parameter geraet fehlt oder ist ungültig")
            store.archive(device)
            send(ex, 200, "application/json", """{"archiviert":true}""")
        }
        else -> send(ex, 404, "text/plain", "Nicht gefunden")
    }
}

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
        ?: return send(ex, 404, "text/plain", "Nicht gefunden")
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

/** Ablage: pro Gerät eine NDJSON-Datei. Zugriffe sind synchronisiert. */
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
