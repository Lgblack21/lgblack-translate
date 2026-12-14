package com.lgblack.translate.speech

import com.lgblack.translate.audio.AudioFrame
import com.lgblack.translate.core.AppLog
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/**
 * Turns PCM16 [AudioFrame]s into partial/final transcript events using a streaming backend.
 *
 * - Partials are emitted only when the hypothesis text changes (no UI spam).
 * - A Final is emitted once per utterance, when the backend reports an endpoint, and only if
 *   it contains text (silence never produces empty subtitles).
 * - All backend calls run on [dispatcher], which must be single-threaded.
 */
class StreamingTranscriber(
    private val openSession: () -> StreamingAsrBackend,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(1),
    private val sessionPrefix: String = System.currentTimeMillis().toString(36),
) : SpeechRecognitionEngine {

    override fun transcribe(frames: Flow<AudioFrame>): Flow<TranscriptEvent> = flow {
        val backend = openSession()
        var index = 0
        var lastPartial = ""
        var startNanos: Long? = null
        var floatBuf = FloatArray(0)
        try {
            frames.collect { frame ->
                if (floatBuf.size != frame.pcm.size) floatBuf = FloatArray(frame.pcm.size)
                pcm16ToFloat(frame.pcm, floatBuf)
                backend.acceptWaveform(floatBuf, frame.sampleRateHz)
                backend.decode()

                val text = normalize(backend.currentText())
                if (text.isNotEmpty() && startNanos == null) startNanos = frame.timestampNanos
                val id = "$sessionPrefix-$index"

                if (backend.isEndpoint()) {
                    if (text.isNotEmpty()) {
                        emit(TranscriptEvent.Final(id, text, startNanos ?: frame.timestampNanos, frame.timestampNanos))
                        AppLog.d(TAG, "final[$id]: $text")
                        index++
                    }
                    backend.reset()
                    lastPartial = ""
                    startNanos = null
                } else if (text != lastPartial) {
                    lastPartial = text
                    emit(TranscriptEvent.Partial(id, text))
                }
            }
        } finally {
            backend.close()
        }
    }.flowOn(dispatcher)

    companion object {
        private const val TAG = "Transcriber"

        fun pcm16ToFloat(src: ShortArray, dst: FloatArray) {
            for (i in src.indices) dst[i] = src[i] / 32768f
        }

        /** Collapses whitespace and capitalises the first letter (Kroko may start lowercase). */
        fun normalize(raw: String): String {
            val t = raw.trim().replace(Regex("\\s+"), " ")
            return t.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        }
    }
}
