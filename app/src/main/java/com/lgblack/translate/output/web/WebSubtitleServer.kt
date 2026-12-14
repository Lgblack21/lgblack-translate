package com.lgblack.translate.output.web

import com.lgblack.translate.core.AppLog
import com.lgblack.translate.output.SubtitleSnapshot
import java.io.BufferedOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Tiny HTTP server on the local network so a smart-TV browser can show the subtitles:
 *   GET /          → full-screen subtitle page
 *   GET /events    → Server-Sent Events stream of [SubtitleSnapshot] JSON
 *   GET /snapshot  → current snapshot (polling fallback)
 * No external dependencies; pure JVM so it is tested with real sockets.
 * Only reachable on the LAN; no authentication (it only exposes the subtitles being shown).
 */
class WebSubtitleServer(
    private val port: Int,
    private val bindAddress: InetAddress? = null,
    private val onClientsChanged: (Int) -> Unit = {},
) {
    private var server: ServerSocket? = null
    private val clients = CopyOnWriteArrayList<OutputStream>()
    private var heartbeat: ScheduledExecutorService? = null
    @Volatile private var current = SubtitleSnapshot()

    val localPort: Int get() = server?.localPort ?: -1
    val clientCount: Int get() = clients.size

    @Throws(IOException::class)
    fun start() {
        val s = ServerSocket(port, 50, bindAddress).also { server = it }
        thread(name = "lgb-web-accept", isDaemon = true) {
            while (!s.isClosed) {
                val socket = try { s.accept() } catch (e: SocketException) { break }
                thread(name = "lgb-web-client", isDaemon = true) { handle(socket) }
            }
        }
        heartbeat = Executors.newSingleThreadScheduledExecutor().also {
            it.scheduleWithFixedDelay({ broadcastRaw(": ping\n\n") }, 15, 15, TimeUnit.SECONDS)
        }
        AppLog.i(TAG, "Listening on port ${s.localPort}")
    }

    fun stop() {
        heartbeat?.shutdownNow(); heartbeat = null
        runCatching { server?.close() }; server = null
        clients.forEach { runCatching { it.close() } }; clients.clear()
        onClientsChanged(0)
        AppLog.i(TAG, "Stopped")
    }

    fun publish(snapshot: SubtitleSnapshot) {
        current = snapshot
        broadcastRaw("data: ${snapshot.toJson()}\n\n")
    }

    private fun broadcastRaw(msg: String) {
        val bytes = msg.toByteArray(Charsets.UTF_8)
        var removed = false
        for (out in clients) {
            try { synchronized(out) { out.write(bytes); out.flush() } } catch (e: IOException) {
                clients.remove(out); runCatching { out.close() }; removed = true
            }
        }
        if (removed) onClientsChanged(clients.size)
    }

    private fun handle(socket: Socket) {
        try {
            socket.soTimeout = 10_000
            val input = socket.getInputStream().bufferedReader(Charsets.ISO_8859_1)
            val requestLine = input.readLine() ?: return socket.close()
            while (true) { val l = input.readLine() ?: break; if (l.isEmpty()) break }
            val parts = requestLine.split(' ')
            val method = parts.getOrNull(0).orEmpty()
            val path = parts.getOrNull(1).orEmpty().substringBefore('?')
            val out = BufferedOutputStream(socket.getOutputStream())
            if (method != "GET") return respond(socket, out, 405, "text/plain", "Method not allowed")
            when (path) {
                "/", "/index.html" -> respond(socket, out, 200, "text/html; charset=utf-8", TvPage.HTML)
                "/snapshot" -> respond(socket, out, 200, "application/json; charset=utf-8", current.toJson())
                "/health" -> respond(socket, out, 200, "text/plain", "ok")
                "/events" -> {
                    socket.soTimeout = 0
                    val head = "HTTP/1.1 200 OK\r\nContent-Type: text/event-stream; charset=utf-8\r\n" +
                        "Cache-Control: no-cache\r\nConnection: keep-alive\r\nAccess-Control-Allow-Origin: *\r\n\r\n" +
                        "retry: 2000\n\ndata: ${current.toJson()}\n\n"
                    synchronized(out) { out.write(head.toByteArray(Charsets.UTF_8)); out.flush() }
                    clients += out
                    onClientsChanged(clients.size)
                    AppLog.i(TAG, "SSE client connected from ${socket.inetAddress.hostAddress}")
                    // The socket stays open; it is closed when a write fails or on stop().
                }
                else -> respond(socket, out, 404, "text/plain", "Not found")
            }
        } catch (e: IOException) {
            runCatching { socket.close() }
        }
    }

    private fun respond(socket: Socket, out: OutputStream, code: Int, type: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val reason = when (code) { 200 -> "OK"; 404 -> "Not Found"; else -> "Method Not Allowed" }
        val head = "HTTP/1.1 $code $reason\r\nContent-Type: $type\r\nContent-Length: ${bytes.size}\r\n" +
            "Cache-Control: no-store\r\nConnection: close\r\n\r\n"
        out.write(head.toByteArray(Charsets.ISO_8859_1)); out.write(bytes); out.flush()
        socket.close()
    }

    private companion object { const val TAG = "WebOut" }
}
