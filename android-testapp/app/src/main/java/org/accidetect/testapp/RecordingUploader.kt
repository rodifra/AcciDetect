/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.accidetect.testapp

import android.content.Context
import android.util.Log
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.zip.GZIPOutputStream

/**
 * Uploads the recordings (IGC files) of finished flights to the project's server for research.
 *
 * After a flight the file is compressed with gzip into a queue folder. From there it is sent in
 * parts of [PART_BYTES], over mobile data or Wi-Fi, whenever the app gets the chance: right after
 * the flight and every time the app is opened. A part that has arrived is not sent again, so a
 * broken connection only costs the current part. The original IGC file stays on the phone.
 */
object RecordingUploader {
    const val QUEUE_DIR = "aufzeichnungen-ausstehend"
    private const val PART_BYTES = 1024 * 1024
    private const val DONE_LIST = "aufzeichnungen-hochgeladen.txt"

    private fun queue(context: Context) = File(context.filesDir, QUEUE_DIR).apply { mkdirs() }

    /** Puts a finished recording into the queue. Blocks while compressing. */
    fun enqueue(context: Context, igc: File) {
        if (!igc.exists() || igc.length() == 0L) return
        val target = File(queue(context), igc.nameWithoutExtension + ".igc.gz")
        if (target.exists()) return
        val tmp = File(target.path + ".tmp")
        GZIPOutputStream(tmp.outputStream().buffered()).use { out -> igc.inputStream().use { it.copyTo(out) } }
        tmp.renameTo(target)
    }

    /** Names (without extension) of the recordings the server has received completely. */
    fun uploaded(context: Context): Set<String> =
        File(context.filesDir, DONE_LIST).takeIf { it.exists() }?.readLines()?.filter { it.isNotBlank() }?.toSet().orEmpty()

    /** Recordings still waiting to be uploaded. */
    fun waiting(context: Context): List<String> =
        queue(context).listFiles { f -> f.name.endsWith(".igc.gz") }.orEmpty().map { it.name.removeSuffix(".igc.gz") }

    /**
     * Sends everything in the queue. Blocks, so do not call it on the UI thread. Returns a short
     * report, or "" if there was nothing to send.
     */
    @Synchronized
    fun sendAll(context: Context, baseUrl: String, device: String): String {
        if (baseUrl.isBlank()) return ""
        val files = queue(context).listFiles { f -> f.name.endsWith(".igc.gz") }.orEmpty().sortedBy { it.name }
        if (files.isEmpty()) return ""
        var sent = 0
        for (f in files) {
            val result = runCatching { send(f, baseUrl, device) }
                .onFailure { Log.w("AcciDetect", "Recording upload", it) }.getOrDefault(false)
            if (result) File(context.filesDir, DONE_LIST).appendText(f.name.removeSuffix(".igc.gz") + "\n")
            if (!result) return if (sent > 0) "$sent recording(s) uploaded, ${files.size - sent} waiting" else "Recordings: ${files.size} waiting for network"
            sent++
        }
        return "$sent recording(s) uploaded"
    }

    /** true when the server has the whole file; the file then leaves the queue. */
    private fun send(file: File, baseUrl: String, device: String): Boolean {
        val stateFile = File(file.path + ".teil")
        var next = stateFile.takeIf { it.exists() }?.readText()?.trim()?.toIntOrNull() ?: 0
        val parts = maxOf(1, ((file.length() + PART_BYTES - 1) / PART_BYTES).toInt())
        val flight = file.name.removeSuffix(".igc.gz")
        while (next < parts) {
            val bytes = readPart(file, next)
            val (code, answer) = post(baseUrl, device, flight, next, bytes, last = next == parts - 1)
            val confirmed = Regex("\"naechster\":(\\d+)").find(answer)?.groupValues?.get(1)?.toIntOrNull()
            when {
                "\"fertig\":true" in answer -> { file.delete(); stateFile.delete(); return true }
                (code == 200 || code == 409) && confirmed != null -> next = confirmed
                else -> return false
            }
            stateFile.writeText(next.toString())
        }
        return false
    }

    /** Part [index] of the file; RandomAccessFile works on every Android version. */
    private fun readPart(file: File, index: Int): ByteArray = java.io.RandomAccessFile(file, "r").use { raf ->
        val start = index.toLong() * PART_BYTES
        val buf = ByteArray(minOf(PART_BYTES.toLong(), raf.length() - start).toInt().coerceAtLeast(0))
        raf.seek(start)
        raf.readFully(buf)
        buf
    }

    private fun post(baseUrl: String, device: String, flight: String, part: Int, bytes: ByteArray, last: Boolean): Pair<Int, String> {
        val url = URL(baseUrl.trimEnd('/') + "/api/v1/aufzeichnung?geraet=" + URLEncoder.encode(device, "UTF-8") +
            "&flug=" + URLEncoder.encode(flight, "UTF-8") + "&teil=$part" + if (last) "&ende=1" else "")
        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            conn.readTimeout = 60_000
            conn.doOutput = true
            conn.instanceFollowRedirects = false
            conn.setFixedLengthStreamingMode(bytes.size)
            conn.setRequestProperty("Content-Type", "application/gzip")
            conn.outputStream.use { it.write(bytes) }
            val code = conn.responseCode
            val body = (if (code < 400) conn.inputStream else conn.errorStream)?.bufferedReader()?.readText().orEmpty()
            return code to body
        } finally {
            conn.disconnect()
        }
    }
}
