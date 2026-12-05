package com.melaik.badboda.core.ui.cast

import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.Inet4Address
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Tiny HTTP server on the phone so a Chromecast on the same Wi-Fi can stream a
 * local video/song (Chromecasts can only play from a URL). Supports byte ranges
 * so the TV can seek.
 */
object LocalMediaServer {
    private sealed interface Item {
        val mime: String
        data class Content(val uri: Uri, override val mime: String) : Item
        data class Bytes(val data: ByteArray, override val mime: String) : Item
    }

    private val items = ConcurrentHashMap<String, Item>()
    private var server: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool()
    private lateinit var appContext: Context

    @Synchronized
    private fun ensureStarted(context: Context): Int {
        appContext = context.applicationContext
        server?.let { if (!it.isClosed) return it.localPort }
        val socket = ServerSocket(0)
        server = socket
        pool.execute {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                pool.execute { handle(client) }
            }
        }
        return socket.localPort
    }

    /** Returns a URL the TV can use for this content, or null when not on Wi-Fi. */
    fun publish(context: Context, uri: Uri, mime: String): String? {
        val ip = wifiAddress(context) ?: return null
        val port = ensureStarted(context)
        val token = UUID.randomUUID().toString()
        items[token] = Item.Content(uri, mime)
        return "http://$ip:$port/m/$token"
    }

    fun publishBytes(context: Context, data: ByteArray, mime: String): String? {
        val ip = wifiAddress(context) ?: return null
        val port = ensureStarted(context)
        val token = UUID.randomUUID().toString()
        items[token] = Item.Bytes(data, mime)
        return "http://$ip:$port/m/$token"
    }

    @Synchronized
    fun stop() {
        runCatching { server?.close() }
        server = null
        items.clear()
    }

    private fun wifiAddress(context: Context): String? = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val props = cm.getLinkProperties(cm.activeNetwork) ?: return null
        props.linkAddresses
            .map { it.address }
            .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
            ?.hostAddress
    }.getOrNull()

    private fun handle(socket: Socket) {
        socket.use { s ->
            runCatching {
                s.soTimeout = 30_000
                val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                val requestLine = reader.readLine() ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2) return
                val method = parts[0]
                val path = parts[1]
                var range: String? = null
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    if (line.startsWith("Range:", ignoreCase = true)) range = line.substringAfter(':').trim()
                }
                val out = s.getOutputStream()
                val token = path.substringAfter("/m/", "").substringBefore('?')
                val item = items[token]
                if (item == null) {
                    out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                    return
                }
                serve(out, item, range, headOnly = method == "HEAD")
            }
        }
    }

    private fun serve(out: OutputStream, item: Item, range: String?, headOnly: Boolean) {
        val total: Long = when (item) {
            is Item.Bytes -> item.data.size.toLong()
            is Item.Content -> appContext.contentResolver.openAssetFileDescriptor(item.uri, "r")
                ?.use { it.length } ?: -1L
        }
        var start = 0L
        var end = if (total > 0) total - 1 else -1L
        var partial = false
        if (range != null && range.startsWith("bytes=") && total > 0) {
            val spec = range.removePrefix("bytes=").split(',').first()
            val a = spec.substringBefore('-')
            val b = spec.substringAfter('-')
            if (a.isNotEmpty()) {
                start = a.toLong()
                if (b.isNotEmpty()) end = minOf(b.toLong(), total - 1)
            } else if (b.isNotEmpty()) {
                start = (total - b.toLong()).coerceAtLeast(0)
            }
            partial = true
        }
        val length = if (end >= start) end - start + 1 else -1L
        val header = buildString {
            append(if (partial) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
            append("Content-Type: ${item.mime}\r\n")
            append("Accept-Ranges: bytes\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            if (length >= 0) append("Content-Length: $length\r\n")
            if (partial) append("Content-Range: bytes $start-$end/$total\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(header.toByteArray())
        if (headOnly) return
        when (item) {
            is Item.Bytes -> out.write(item.data, start.toInt(), length.toInt())
            is Item.Content -> appContext.contentResolver.openInputStream(item.uri)?.use { input ->
                var skipped = 0L
                while (skipped < start) {
                    val n = input.skip(start - skipped)
                    if (n <= 0) break
                    skipped += n
                }
                val buffer = ByteArray(64 * 1024)
                var remaining = if (length >= 0) length else Long.MAX_VALUE
                while (remaining > 0) {
                    val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                    remaining -= read
                }
            }
        }
        out.flush()
    }
}
