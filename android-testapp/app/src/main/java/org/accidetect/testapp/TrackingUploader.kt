/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.testapp

import android.util.Log
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.accidetect.core.report.TrackingJson

/**
 * Collects JSON lines and sends them to the tracker every few seconds. Without network (mountains!)
 * the lines stay in the queue and are sent later. Whatever has not been sent when stopping ends up
 * in [pendingDir] and is resent at the next start or via [sendPending] as soon as the tracker is
 * reachable (e.g. on Wi-Fi at home). In addition everything is written to [archive] so nothing is
 * lost.
 */
class TrackingUploader(
    private val baseUrl: String,
    private val device: String,
    private val archive: File?,
    private val pendingDir: File? = null,
) {
    private val queue = ArrayList<String>()
    private val executor = Executors.newSingleThreadScheduledExecutor()
    /** Starts with the current time, so that numbers of a later session are always higher. */
    private var seq = System.currentTimeMillis()

    @Volatile var lastResult: String = "nothing sent yet"
        private set

    /** Last time a batch arrived at the tracker; 0 = not yet. */
    @Volatile var lastSentMs: Long = 0
        private set

    val enabled: Boolean get() = baseUrl.isNotBlank()

    fun start() {
        loadPending()
        executor.scheduleWithFixedDelay({ runCatching { flush() } }, 5, 5, TimeUnit.SECONDS)
    }

    @Synchronized
    fun nextSeq(): Long = ++seq

    @Synchronized
    fun add(line: String) {
        archive?.appendText(line + "\n")
        if (!enabled) return
        queue += line
        if (queue.size > MAX_QUEUE) queue.subList(0, queue.size - MAX_QUEUE).clear()
    }

    /** From here on the map starts empty and older confirmations no longer count. */
    fun addRestart(text: String, name: String = "") = add(TrackingJson.restart(device, nextSeq(), System.currentTimeMillis(), text, name))

    /** Reset without running monitoring. Blocks, so do not call it on the UI thread. */
    fun sendRestart() {
        loadPending()
        addRestart("App reset")
        while (queueSize() > 0 && flush()) Unit
        savePending()
    }

    fun stop() {
        executor.execute { runCatching { flush() } }
        executor.shutdown()
        executor.awaitTermination(10, TimeUnit.SECONDS)
        savePending()
    }

    /** Resend without running monitoring. Blocks, so do not call it on the UI thread. */
    fun sendPending(): String {
        loadPending()
        val before = queueSize()
        if (before == 0) return ""
        while (queueSize() > 0 && flush()) Unit
        savePending()
        val left = queueSize()
        return if (left == 0) "$before tracking lines resent" else "Tracking: $left lines still waiting ($lastResult)"
    }

    private fun pendingFile(): File? =
        pendingDir?.let { File(it, URLEncoder.encode(device, "UTF-8") + ".ndjson") }

    @Synchronized
    private fun loadPending() {
        if (!enabled) return
        val f = pendingFile() ?: return
        if (!f.exists()) return
        runCatching {
            val old = f.readLines().filter { it.isNotBlank() }
            queue.addAll(0, old)
            f.delete()
        }.onFailure { Log.w("AcciDetect", "Pending tracking data", it) }
    }

    @Synchronized
    private fun savePending() {
        if (!enabled || queue.isEmpty()) return
        val f = pendingFile() ?: return
        runCatching {
            f.parentFile?.mkdirs()
            f.appendText(queue.joinToString("\n", postfix = "\n"))
            queue.clear()
        }.onFailure { Log.w("AcciDetect", "Pending tracking data", it) }
    }

    /**
     * what3words address of a position, from the tracker (which holds the what3words API key).
     * Null if the tracker has no key, there is no network or it takes longer than 4 s.
     */
    fun fetchW3w(lat: Double, lon: Double, lang: String): String? {
        if (!enabled) return null
        return runCatching {
            val url = URL(baseUrl.trimEnd('/') + "/api/v1/w3w?geraet=" + URLEncoder.encode(device, "UTF-8") +
                "&lat=$lat&lon=$lon&lang=$lang")
            val conn = url.openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 4000
                conn.readTimeout = 4000
                if (conn.responseCode != 200) return null
                conn.inputStream.bufferedReader().readText().trim().takeIf { Regex("^[^\\s/.]+\\.[^\\s/.]+\\.[^\\s/.]+$").matches(it) }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    /** Contacts (0-based) who confirmed the alarm on the tracking map. Blocks; empty on any error. */
    fun fetchAcks(): List<Int> {
        if (!enabled) return emptyList()
        return runCatching {
            val url = URL(baseUrl.trimEnd('/') + "/api/v1/acks?geraet=" + URLEncoder.encode(device, "UTF-8"))
            val conn = url.openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                if (conn.responseCode != 200) return emptyList()
                val body = conn.inputStream.bufferedReader().readText()
                Regex("\"kontakt\":(\\d+)").findAll(body).map { it.groupValues[1].toInt() }.distinct().toList()
            } finally {
                conn.disconnect()
            }
        }.getOrElse { emptyList() }
    }

    /** true if a batch has arrived. */
    private fun flush(): Boolean {
        if (!enabled) return false
        val batch = synchronized(this) { queue.take(BATCH).toList() }
        if (batch.isEmpty()) return false
        try {
            val code = post(batch)
            if (code == 200) {
                synchronized(this) { queue.subList(0, minOf(batch.size, queue.size)).clear() }
                lastResult = "${batch.size} lines sent"
                lastSentMs = System.currentTimeMillis()
                return true
            }
            lastResult = "${explain(code)} (${queueSize()} waiting)"
        } catch (e: Exception) {
            lastResult = "${explain(e)} (${queueSize()} waiting)"
            Log.w("AcciDetect", "Tracking", e)
        }
        return false
    }

    /**
     * Sends one note line and reports in plain words what happened. Makes the device appear on the
     * map without starting monitoring. Blocks, so do not call it on the UI thread.
     */
    fun testConnection(): String {
        if (!enabled) return "No tracker address entered"
        return try {
            val code = post(listOf(TrackingJson.note(device, nextSeq(), System.currentTimeMillis(), "Connection test")))
            if (code == 200) "Connection OK. Tap \"Open tracking map\" to see the device." else explain(code)
        } catch (e: Exception) {
            Log.w("AcciDetect", "Tracking test", e)
            explain(e)
        }
    }

    private fun post(lines: List<String>): Int {
        val url = URL(baseUrl.trimEnd('/') + "/api/v1/upload?geraet=" + URLEncoder.encode(device, "UTF-8"))
        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.doOutput = true
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("Content-Type", "application/x-ndjson; charset=utf-8")
            conn.outputStream.use { it.write(lines.joinToString("\n", postfix = "\n").toByteArray()) }
            return conn.responseCode
        } finally {
            conn.disconnect()
        }
    }

    private fun explain(code: Int) = when (code) {
        400 -> "Error 400: the tracker rejected the device ID"
        401 -> "Error 401: this tracker still requires a token (older tracker version)"
        507 -> "Error 507: tracker storage full"
        404 -> "Error 404: tracker address wrong (expected e.g. https://accidetect.zagboom.ch/tracking)"
        301, 302, 307, 308 -> "Error $code: redirected – use https:// in the tracker address"
        else -> "Error $code from the tracker"
    }

    private fun explain(e: Exception) = when (e) {
        is java.net.MalformedURLException -> "Tracker address invalid: ${e.message}"
        is java.net.UnknownHostException -> "Tracker not found (no network or address wrong)"
        is java.net.SocketTimeoutException -> "Tracker does not answer (timeout)"
        is javax.net.ssl.SSLException -> "HTTPS error: ${e.message}"
        else -> "no network (${e.javaClass.simpleName}: ${e.message})"
    }

    @Synchronized
    fun queueSize() = queue.size

    companion object {
        const val PENDING_DIR = "tracking-ausstehend"
        private const val BATCH = 500
        private const val MAX_QUEUE = 50_000
    }
}
