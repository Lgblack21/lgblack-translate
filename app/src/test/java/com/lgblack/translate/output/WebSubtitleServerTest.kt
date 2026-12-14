package com.lgblack.translate.output

import com.lgblack.translate.output.web.WebSubtitleServer
import com.lgblack.translate.subtitle.SubtitlePosition
import com.lgblack.translate.subtitle.SubtitleStyle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.BufferedReader
import java.net.InetAddress
import java.net.Socket

class WebSubtitleServerTest {
    private lateinit var server: WebSubtitleServer
    private var clients = -1

    @Before fun setUp() {
        server = WebSubtitleServer(0, InetAddress.getLoopbackAddress()) { clients = it }
        server.start()
    }

    @After fun tearDown() = server.stop()

    private fun request(path: String): Pair<String, BufferedReader> {
        val s = Socket("127.0.0.1", server.localPort)
        s.soTimeout = 5000
        s.getOutputStream().write("GET $path HTTP/1.1\r\nHost: tv\r\n\r\n".toByteArray())
        val r = s.getInputStream().bufferedReader()
        return r.readLine() to r
    }

    private fun headersAndBody(r: BufferedReader): String {
        while (r.readLine().isNotEmpty()) {}
        return r.readText()
    }

    @Test fun servesPage() {
        val (status, r) = request("/")
        assertEquals("HTTP/1.1 200 OK", status)
        val body = headersAndBody(r)
        assertTrue(body.contains("EventSource"))
        assertTrue(body.contains("LGBlack Translate"))
    }

    @Test fun snapshotAndNotFound() {
        server.publish(SubtitleSnapshot(seq = 7, source = "Hi", translated = "Hai"))
        val (status, r) = request("/snapshot?t=1")
        assertEquals("HTTP/1.1 200 OK", status)
        val body = headersAndBody(r)
        assertTrue(body, body.contains("\"seq\":7") && body.contains("\"translated\":\"Hai\""))
        assertEquals("HTTP/1.1 404 Not Found", request("/nope").first)
    }

    @Test fun streamsUpdatesOverSse() {
        server.publish(SubtitleSnapshot(seq = 1, source = "First", translated = "Pertama"))
        val (status, r) = request("/events")
        assertEquals("HTTP/1.1 200 OK", status)
        var line: String
        do { line = r.readLine() } while (!line.startsWith("data:"))
        assertTrue(line.contains("Pertama"))
        Thread.sleep(100)
        assertEquals(1, clients)
        assertEquals(1, server.clientCount)
        server.publish(SubtitleSnapshot(seq = 2, source = "Second", translated = "Kedua \"kutip\""))
        do { line = r.readLine() } while (!line.startsWith("data:"))
        assertTrue(line, line.contains("\"translated\":\"Kedua \\\"kutip\\\"\""))
    }

    @Test fun jsonEscaping() {
        val json = SubtitleSnapshot(
            seq = 3, source = "a\"b\\c\nd", translated = "é ✓", partial = "\u0001",
            style = SubtitleStyle(position = SubtitlePosition.TOP),
        ).toJson()
        assertTrue(json, json.contains("\"source\":\"a\\\"b\\\\c\\nd\""))
        assertTrue(json.contains("\"translated\":\"é ✓\""))
        assertTrue(json.contains("\"partial\":\"\\u0001\""))
        assertTrue(json.contains("\"position\":\"top\""))
    }
}
