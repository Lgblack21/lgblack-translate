package com.lgblack.translate.translation.cloud

import com.lgblack.translate.settings.CloudAiSettings
import com.lgblack.translate.subtitle.SubtitleHistoryRepository
import com.lgblack.translate.subtitle.SubtitleLine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections

class CloudTranslationRefinerTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val history = SubtitleHistoryRepository()
    private val settings = MutableStateFlow(CloudAiSettings(enabled = true, appToken = "t"))
    private val url = MutableStateFlow("https://gw.example")
    private val calls = Collections.synchronizedList(mutableListOf<Pair<List<String>, List<Pair<String, String>>>>())
    @Volatile private var failWith: Exception? = null
    @Volatile private var now = 1_000L

    private val translator = CloudBatchTranslator { lines, ctx ->
        calls += lines to ctx
        failWith?.let { throw it }
        lines.map { "CLAUDE:$it" }
    }

    private fun refiner(batchWindowMs: Long = 0) = CloudTranslationRefiner(
        history, translator, settings, url, scope, clock = { now }, batchWindowMs = batchWindowMs, pauseAfterErrorMs = 30_000,
    )

    private fun line(id: String, ts: Long = now, awaiting: Boolean = true) = SubtitleLine(
        id = id, source = "src $id", translated = "mlkit $id", timestampMillis = ts,
        origin = SubtitleLine.Origin.SPEECH, provider = SubtitleLine.PROVIDER_MLKIT, awaitingCloud = awaiting,
    )

    private fun lineById(id: String) = history.lines.value.first { it.id == id }

    private fun awaitUntil(cond: () -> Boolean) = runBlocking { withTimeout(3_000) { while (!cond()) delay(5) } }

    @After fun tearDown() = scope.cancel()

    @Test fun replacesMlKitTextWithClaudeAndKeepsContext() {
        val r = refiner()
        awaitUntil { r.status.value.configured }
        assertTrue(r.shouldRefine())

        history.add(line("1"))
        awaitUntil { !lineById("1").awaitingCloud }
        assertEquals("CLAUDE:src 1", lineById("1").translated)
        assertEquals(SubtitleLine.PROVIDER_CLOUD, lineById("1").provider)

        history.add(line("2"))
        awaitUntil { !lineById("2").awaitingCloud }
        assertEquals(listOf("src 1" to "CLAUDE:src 1"), calls.last().second) // previous line sent as context
        assertEquals(2, r.status.value.translatedLines)
    }

    @Test fun linesArrivingTogetherGoInOneBatchInOrder() {
        val r = refiner(batchWindowMs = 150)
        awaitUntil { r.status.value.configured }
        history.add(line("a")); history.add(line("b")); history.add(line("c"))
        awaitUntil { history.lines.value.none { it.awaitingCloud } }
        assertEquals(1, calls.size)
        assertEquals(listOf("src a", "src b", "src c"), calls.single().first)
    }

    @Test fun failureKeepsMlKitTextAndPauses() {
        failWith = GatewayException("Saldo Claude API habis", 402, retryable = false)
        val r = refiner()
        awaitUntil { r.status.value.configured }
        history.add(line("1"))
        awaitUntil { !lineById("1").awaitingCloud }
        assertEquals("mlkit 1", lineById("1").translated)
        assertEquals(SubtitleLine.PROVIDER_MLKIT, lineById("1").provider)
        assertNotNull(r.status.value.lastError)
        assertFalse(r.shouldRefine()) // paused: new lines stay ML Kit only
        now += 31_000
        assertTrue(r.shouldRefine())
    }

    @Test fun mlKitFailureCanBeRescuedByClaude() {
        val r = refiner()
        awaitUntil { r.status.value.configured }
        history.add(line("1").copy(translated = null, translationFailed = true))
        awaitUntil { !lineById("1").awaitingCloud }
        assertEquals("CLAUDE:src 1", lineById("1").translated)
        assertFalse(lineById("1").translationFailed)
    }

    @Test fun staleLinesAreNotSent() {
        val r = refiner()
        awaitUntil { r.status.value.configured }
        history.add(line("old", ts = now - 60_000))
        awaitUntil { !lineById("old").awaitingCloud }
        assertTrue(calls.isEmpty())
        assertEquals("mlkit old", lineById("old").translated)
    }

    @Test fun disabledOrUnconfiguredDoesNotRefine() {
        settings.value = CloudAiSettings(enabled = false, appToken = "t")
        val r = refiner()
        awaitUntil { r.status.value.configured && !r.status.value.enabled }
        assertFalse(r.shouldRefine())
        settings.value = CloudAiSettings(enabled = true, appToken = "")
        awaitUntil { r.status.value.enabled && !r.status.value.configured }
        assertFalse(r.shouldRefine())
        // A line flagged anyway (settings changed meanwhile) is released, not sent.
        history.add(line("x"))
        awaitUntil { !lineById("x").awaitingCloud }
        assertTrue(calls.isEmpty())
    }
}
