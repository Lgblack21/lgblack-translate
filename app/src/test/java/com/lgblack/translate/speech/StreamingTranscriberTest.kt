package com.lgblack.translate.speech

import com.lgblack.translate.audio.AudioFrame
import com.lgblack.translate.audio.AudioLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Scripted backend: frame i makes the hypothesis script[i]; "|" marks an endpoint. */
private class ScriptedBackend(private val script: List<String>) : StreamingAsrBackend {
    var frame = -1; var closed = false; var resets = 0; var samplesSeen = 0
    var lastFirstSample = 0f
    override fun acceptWaveform(samples: FloatArray, sampleRate: Int) {
        frame++; samplesSeen += samples.size; lastFirstSample = samples[0]
        assertEquals(16000, sampleRate)
    }
    override fun decode() {}
    override fun isEndpoint() = script[frame].endsWith("|")
    override fun currentText() = script[frame].removeSuffix("|")
    override fun reset() { resets++ }
    override fun close() { closed = true }
}

class StreamingTranscriberTest {
    private fun frames(n: Int) = (0 until n).map {
        AudioFrame(ShortArray(320) { 16384 }, 16000, it * 20_000_000L, AudioLevel.SILENT, false)
    }

    private fun run(script: List<String>): Pair<List<TranscriptEvent>, ScriptedBackend> {
        val backend = ScriptedBackend(script)
        val t = StreamingTranscriber({ backend }, Dispatchers.Unconfined, "s")
        val events = runBlocking { t.transcribe(frames(script.size).asFlow()).toList() }
        return events to backend
    }

    @Test fun emitsPartialsOnlyOnChangeThenFinal() {
        val (ev, backend) = run(listOf("", "hello", "hello", "hello there", "hello there.|", ""))
        assertEquals(
            listOf(
                TranscriptEvent.Partial("s-0", "Hello"),
                TranscriptEvent.Partial("s-0", "Hello there"),
            ),
            ev.filterIsInstance<TranscriptEvent.Partial>(),
        )
        val finals = ev.filterIsInstance<TranscriptEvent.Final>()
        assertEquals(1, finals.size)
        assertEquals("Hello there.", finals[0].text)
        assertEquals("s-0", finals[0].utteranceId)
        assertEquals(1 * 20_000_000L, finals[0].audioStartNanos) // first frame with text
        assertEquals(4 * 20_000_000L, finals[0].audioEndNanos)
        assertEquals(1, backend.resets)
        assertTrue("backend must be closed", backend.closed)
        assertEquals(6 * 320, backend.samplesSeen)
        assertEquals(0.5f, backend.lastFirstSample, 1e-6f) // PCM16 16384 → 0.5
    }

    @Test fun silentEndpointProducesNoFinalButResets() {
        val (ev, backend) = run(listOf("", "|", "", "go|"))
        val finals = ev.filterIsInstance<TranscriptEvent.Final>()
        assertEquals(listOf("Go"), finals.map { it.text })
        assertEquals("s-0", finals[0].utteranceId) // ids only advance on real finals
        assertEquals(2, backend.resets)
    }

    @Test fun consecutiveUtterancesGetDistinctIds() {
        val (ev, _) = run(listOf("one.|", "two|", "three|"))
        assertEquals(listOf("s-0", "s-1", "s-2"), ev.filterIsInstance<TranscriptEvent.Final>().map { it.utteranceId })
    }

    @Test fun normalize() {
        assertEquals("Ask not what", StreamingTranscriber.normalize("  ask   not\twhat "))
        assertEquals("", StreamingTranscriber.normalize("   "))
        assertEquals("OK", StreamingTranscriber.normalize("OK"))
    }
}
