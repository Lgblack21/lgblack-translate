package com.lgblack.translate.session

import com.lgblack.translate.speech.TranscriptEvent
import com.lgblack.translate.subtitle.SubtitleHistoryRepository
import com.lgblack.translate.translation.TranslationContext
import com.lgblack.translate.translation.TranslationEngine
import com.lgblack.translate.translation.TranslationResult
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeTranslator(val fail: Set<String> = emptySet()) : TranslationEngine {
    val contexts = mutableListOf<TranslationContext>()
    override suspend fun translate(text: String, context: TranslationContext): TranslationResult {
        contexts += context
        if (text in fail) throw IllegalStateException("boom")
        return TranslationResult("ID:$text", 1, "fake")
    }
}

class SubtitlePipelineTest {
    private var now = 0L

    @Test fun finalsAreTranslatedInOrderWithLatency() = runBlocking {
        val history = SubtitleHistoryRepository()
        val translator = FakeTranslator()
        val p = SubtitlePipeline(translator, history, nanoTime = { now }, wallClock = { 0L })
        now = 250_000_000L // translation finishes 250 ms after endpoint at t=0
        p.run(flow {
            emit(TranscriptEvent.Partial("u0", "Hello"))
            emit(TranscriptEvent.Final("u0", "Hello there.", 0, 0))
            emit(TranscriptEvent.Final("u1", "Watch out!", 0, 0))
        })
        val lines = history.lines.value.reversed()
        assertEquals(listOf("ID:Hello there.", "ID:Watch out!"), lines.map { it.translated })
        assertEquals(250L, lines[0].latencyMillis)
        assertEquals(2, p.latency.value.count)
        assertEquals(250L, p.latency.value.averageMillis)
        assertEquals("", p.partialText.value)
        // Context grows with previous pairs (for context-aware engines).
        assertEquals(emptyList<Pair<String, String>>(), translator.contexts[0].history)
        assertEquals(listOf("Hello there." to "ID:Hello there."), translator.contexts[1].history)
    }

    @Test fun duplicateFinalIsNotTranslatedTwice() = runBlocking {
        val history = SubtitleHistoryRepository()
        val translator = FakeTranslator()
        SubtitlePipeline(translator, history).run(flow {
            emit(TranscriptEvent.Final("u0", "Go go go!", 0, 0))
            emit(TranscriptEvent.Final("u1", "Go go go!", 0, 0))
        })
        assertEquals(1, history.lines.value.size)
        assertEquals(1, translator.contexts.size)
    }

    @Test fun failureIsMarkedAndPipelineContinues() = runBlocking {
        val history = SubtitleHistoryRepository()
        val p = SubtitlePipeline(FakeTranslator(fail = setOf("Bad.")), history)
        p.run(flow {
            emit(TranscriptEvent.Final("u0", "Bad.", 0, 0))
            emit(TranscriptEvent.Final("u1", "Good.", 0, 0))
        })
        val lines = history.lines.value.reversed()
        assertTrue(lines[0].translationFailed)
        assertNull(lines[0].translated)
        assertEquals("ID:Good.", lines[1].translated)
        assertNull(p.lastError.value) // cleared by the later success
    }

    @Test fun everySentenceOfAFinalIsItsOwnLine() = runBlocking {
        val history = SubtitleHistoryRepository()
        val text = "We need to move now. The bridge is about to collapse and the enemy is right behind us. " +
            "Grab the supplies. Meet me at the extraction point before nightfall."
        SubtitlePipeline(FakeTranslator(), history).run(flow { emit(TranscriptEvent.Final("u0", text, 0, 0)) })
        assertEquals(listOf("u0.0", "u0.1", "u0.2", "u0.3"), history.lines.value.reversed().map { it.id })
    }

    @Test fun quickExchangeIsSplitWhileStillSpeaking() = runBlocking {
        // Two characters with no pause long enough for an endpoint: one utterance, growing partials.
        val history = SubtitleHistoryRepository()
        val p = SubtitlePipeline(FakeTranslator(), history)
        val partialsSeen = mutableListOf<String>()
        p.run(flow {
            emit(TranscriptEvent.Partial("u0", "Where were you last night? I"))
            emit(TranscriptEvent.Partial("u0", "Where were you last night? I told you"))
            partialsSeen += p.partialText.value
            emit(TranscriptEvent.Partial("u0", "Where were you last night? I told you already. Get in"))
            emit(TranscriptEvent.Partial("u0", "Where were you last night? I told you already. Get in the car"))
            partialsSeen += p.partialText.value
            emit(TranscriptEvent.Final("u0", "Where were you last night? I told you already. Get in the car.", 0, 0))
        })
        assertEquals(
            listOf("Where were you last night?", "I told you already.", "Get in the car."),
            history.lines.value.reversed().map { it.source },
        )
        assertEquals(listOf("u0.0", "u0.1", "u0.2"), history.lines.value.reversed().map { it.id })
        assertEquals(listOf("I told you", "Get in the car"), partialsSeen)
        assertTrue(history.lines.value.all { it.translated != null })
    }
}
