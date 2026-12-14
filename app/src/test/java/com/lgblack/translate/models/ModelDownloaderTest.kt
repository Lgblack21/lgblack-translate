package com.lgblack.translate.models

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException
import java.net.ServerSocket
import kotlin.concurrent.thread
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.random.Random

class ModelDownloaderTest {
    private val payload = Random(42).nextBytes(300_000)
    private val sha = MessageDigest.getInstance("SHA-256").digest(payload).joinToString("") { "%02x".format(it) }
    private lateinit var server: ServerSocket
    private lateinit var dir: File
    private val rangeHeaders = mutableListOf<String?>()
    private var honorRange = true

    @Before fun setUp() {
        dir = Files.createTempDirectory("dl").toFile()
        server = ServerSocket(0)
        // Minimal HTTP/1.1 server: one request per connection, supports "Range: bytes=N-".
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = try { server.accept() } catch (e: Exception) { break }
                socket.use { sock ->
                    val reader = sock.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                    var range: String? = null
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        if (line.startsWith("Range:", ignoreCase = true)) range = line.substringAfter(":").trim()
                    }
                    synchronized(rangeHeaders) { rangeHeaders += range }
                    val start = if (honorRange && range != null) range.removePrefix("bytes=").removeSuffix("-").toInt() else 0
                    val body = payload.copyOfRange(start, payload.size)
                    val status = if (start > 0) "206 Partial Content" else "200 OK"
                    val out = sock.getOutputStream()
                    out.write("HTTP/1.1 $status\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                    out.write(body); out.flush()
                }
            }
        }
    }

    @After fun tearDown() { server.close(); dir.deleteRecursively() }

    private val url get() = "http://127.0.0.1:${server.localPort}/model.bin"

    @Test fun downloadsAndVerifies() = runBlocking {
        val dest = File(dir, "m/model.bin"); var last = 0L
        ModelDownloader().download(url, dest, payload.size.toLong(), sha) { last = it }
        assertArrayEquals(payload, dest.readBytes())
        assertEquals(payload.size.toLong(), last)
        assertFalse(File(dest.path + ".part").exists())
    }

    @Test fun resumesFromPartialFile() = runBlocking {
        val dest = File(dir, "model.bin")
        File(dest.path + ".part").writeBytes(payload.copyOfRange(0, 100_000))
        ModelDownloader().download(url, dest, payload.size.toLong(), sha)
        assertEquals("bytes=100000-", rangeHeaders.single())
        assertArrayEquals(payload, dest.readBytes())
    }

    @Test fun restartsWhenServerIgnoresRange() = runBlocking {
        honorRange = false
        val dest = File(dir, "model.bin")
        File(dest.path + ".part").writeBytes(payload.copyOfRange(0, 100_000))
        ModelDownloader().download(url, dest, payload.size.toLong(), sha)
        assertArrayEquals(payload, dest.readBytes())
    }

    @Test fun checksumMismatchDeletesFile() = runBlocking {
        val dest = File(dir, "model.bin")
        try {
            ModelDownloader().download(url, dest, payload.size.toLong(), "0".repeat(64))
            fail("expected IOException")
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("Checksum"))
        }
        assertFalse(dest.exists()); assertFalse(File(dest.path + ".part").exists())
    }

    @Test fun alreadyValidFileIsNotDownloadedAgain() = runBlocking {
        val dest = File(dir, "model.bin"); dest.writeBytes(payload)
        ModelDownloader().download(url, dest, payload.size.toLong(), sha)
        assertTrue(rangeHeaders.isEmpty())
    }

    @Test fun catalogIsConsistent() {
        val spec = AsrModelCatalog.KROKO_EN
        assertEquals(4, spec.files.size)
        spec.files.forEach { assertEquals(64, it.sha256.length); assertTrue(it.sizeBytes > 0) }
        assertTrue(spec.urlOf(spec.encoder).startsWith("https://huggingface.co/"))
        assertTrue(spec.urlOf(spec.encoder).endsWith("/resolve/572aaf4e2e0c603c3fc2a574d096e755a178faa1/encoder.onnx"))
    }
}
