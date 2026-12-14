package com.lgblack.translate.session

import com.lgblack.translate.core.AppLog
import com.lgblack.translate.speech.TranscriptEvent
import com.lgblack.translate.subtitle.SubtitleHistoryRepository
import com.lgblack.translate.subtitle.SubtitleLine
import com.lgblack.translate.translation.SentenceCommitter
import com.lgblack.translate.translation.TranslationContext
import com.lgblack.translate.translation.TranslationEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class LatencyStats(val lastMillis: Long? = null, val averageMillis: Long? = null, val count: Int = 0) {
    fun add(ms: Long): LatencyStats {
        val n = count + 1
        val avg = ((averageMillis ?: 0L) * count + ms) / n
        return LatencyStats(ms, avg, n)
    }
}

/**
 * Transcript events → bilingual subtitle lines.
 *
 * Partials update [partialText] live. Every sentence becomes its own subtitle line: finished
 * sentences are committed while the utterance is still running (see [SentenceCommitter]), the
 * rest when the Final arrives, so quick exchanges between characters are not glued together.
 * Lines are translated in order on a single worker so they never appear out of sequence.
 * Latency = sentence committed (or end of utterance detected) → translation ready.
 */
class SubtitlePipeline(
    private val translator: TranslationEngine,
    private val history: SubtitleHistoryRepository,
    private val nanoTime: () -> Long = System::nanoTime,
    private val wallClock: () -> Long = System::currentTimeMillis,
    private val contextSize: Int = 6,
    /** Asked when a line is ready: true if the cloud refiner will improve it (see CloudTranslationRefiner). */
    private val cloudPending: () -> Boolean = { false },
) {
    private val _partial = MutableStateFlow("")
    val partialText: StateFlow<String> = _partial.asStateFlow()

    private val _latency = MutableStateFlow(LatencyStats())
    val latency: StateFlow<LatencyStats> = _latency.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private class Job(val line: SubtitleLine, val endNanos: Long)

    suspend fun run(events: Flow<TranscriptEvent>) = coroutineScope {
        val queue = Channel<Job>(Channel.UNLIMITED)
        val context = ArrayDeque<Pair<String, String>>()

        launch {
            for (job in queue) {
                val line = job.line
                try {
                    val r = translator.translate(line.source, TranslationContext(history = context.toList()))
                    val latency = (nanoTime() - job.endNanos) / 1_000_000
                    history.add(
                        line.copy(
                            translated = r.text,
                            latencyMillis = latency,
                            provider = SubtitleLine.PROVIDER_MLKIT,
                            awaitingCloud = cloudPending(),
                        )
                    )
                    _latency.value = _latency.value.add(latency)
                    _lastError.value = null
                    context.addLast(line.source to r.text)
                    while (context.size > contextSize) context.removeFirst()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AppLog.e(TAG, "Translation failed for ${line.id}", e)
                    history.add(line.copy(translationFailed = true, awaitingCloud = cloudPending()))
                    _lastError.value = e.message ?: "Terjemahan gagal"
                }
            }
        }

        try {
            val committer = SentenceCommitter()
            var lineIndex = 0
            fun emit(utteranceId: String, source: String, endNanos: Long) {
                val line = SubtitleLine(
                    id = "$utteranceId.${lineIndex++}",
                    source = source,
                    translated = null,
                    timestampMillis = wallClock(),
                    origin = SubtitleLine.Origin.SPEECH,
                )
                if (history.add(line)) queue.trySend(Job(line, endNanos))
            }
            var currentUtterance: String? = null
            events.collect { ev ->
                when (ev) {
                    is TranscriptEvent.Partial -> {
                        if (ev.utteranceId != currentUtterance) { currentUtterance = ev.utteranceId; lineIndex = 0 }
                        val update = committer.onPartial(ev.utteranceId, ev.text)
                        update.committed.forEach { emit(ev.utteranceId, it, nanoTime()) }
                        _partial.value = update.pending
                    }
                    is TranscriptEvent.Final -> {
                        if (ev.utteranceId != currentUtterance) lineIndex = 0
                        currentUtterance = null
                        _partial.value = ""
                        committer.onFinal(ev.utteranceId, ev.text).forEach { emit(ev.utteranceId, it, ev.audioEndNanos) }
                    }
                    is TranscriptEvent.Failure -> _lastError.value = ev.message
                }
            }
        } finally {
            queue.close() // let pending translations finish when the event flow ends normally
            _partial.value = ""
        }
    }

    private companion object { const val TAG = "Pipeline" }
}
