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

/**
 * Sammelt JSON-Zeilen und sendet sie alle paar Sekunden an tools-tracker. Ohne Netz (Berge!)
 * bleiben die Zeilen in der Warteschlange und werden später gesendet. Was beim Beenden noch nicht
 * gesendet ist, landet in [pendingDir] und wird beim nächsten Start oder per [sendPending]
 * nachgesendet, sobald der Tracker erreichbar ist (z. B. im WLAN zu Hause). Zusätzlich wird
 * alles in [archive] geschrieben, damit nichts verloren geht.
 */
class TrackingUploader(
    private val baseUrl: String,
    private val token: String,
    private val device: String,
    private val archive: File?,
    private val pendingDir: File? = null,
) {
    private val queue = ArrayList<String>()
    private val executor = Executors.newSingleThreadScheduledExecutor()
    private var seq = 0L

    @Volatile var lastResult: String = "noch nichts gesendet"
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

    fun stop() {
        executor.execute { runCatching { flush() } }
        executor.shutdown()
        executor.awaitTermination(10, TimeUnit.SECONDS)
        savePending()
    }

    /** Nachsenden ohne laufende Überwachung. Blockiert, also nicht im UI-Thread aufrufen. */
    fun sendPending(): String {
        loadPending()
        val before = queueSize()
        if (before == 0) return ""
        while (queueSize() > 0 && flush()) Unit
        savePending()
        val left = queueSize()
        return if (left == 0) "$before nachgesendete Tracking-Zeilen" else "Tracking: $left Zeilen warten weiter ($lastResult)"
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
        }.onFailure { Log.w("AcciDetect", "Ausstehende Tracking-Daten", it) }
    }

    @Synchronized
    private fun savePending() {
        if (!enabled || queue.isEmpty()) return
        val f = pendingFile() ?: return
        runCatching {
            f.parentFile?.mkdirs()
            f.appendText(queue.joinToString("\n", postfix = "\n"))
            queue.clear()
        }.onFailure { Log.w("AcciDetect", "Ausstehende Tracking-Daten", it) }
    }

    /** true, wenn ein Paket angekommen ist. */
    private fun flush(): Boolean {
        if (!enabled) return false
        val batch = synchronized(this) { queue.take(BATCH).toList() }
        if (batch.isEmpty()) return false
        val url = URL(baseUrl.trimEnd('/') + "/api/v1/upload?geraet=" + URLEncoder.encode(device, "UTF-8"))
        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.doOutput = true
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Content-Type", "application/x-ndjson; charset=utf-8")
            conn.outputStream.use { it.write(batch.joinToString("\n", postfix = "\n").toByteArray()) }
            val code = conn.responseCode
            if (code == 200) {
                synchronized(this) { queue.subList(0, minOf(batch.size, queue.size)).clear() }
                lastResult = "${batch.size} Zeilen gesendet"
                return true
            }
            lastResult = "Fehler $code"
        } catch (e: Exception) {
            lastResult = "kein Netz (${queueSize()} wartend)"
            Log.w("AcciDetect", "Tracking", e)
        } finally {
            conn.disconnect()
        }
        return false
    }

    @Synchronized
    fun queueSize() = queue.size

    companion object {
        const val PENDING_DIR = "tracking-ausstehend"
        private const val BATCH = 500
        private const val MAX_QUEUE = 50_000
    }
}
