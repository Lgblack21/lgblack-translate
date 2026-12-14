package com.lgblack.translate.speech

/**
 * One recognition stream of a streaming ASR engine. Not thread-safe: use from one thread.
 * Abstracted so [StreamingTranscriber] is unit-testable without native code.
 */
interface StreamingAsrBackend : AutoCloseable {
    fun acceptWaveform(samples: FloatArray, sampleRate: Int)
    /** Decodes all frames that are ready. */
    fun decode()
    /** True when the engine detected the end of an utterance (trailing silence / max length). */
    fun isEndpoint(): Boolean
    /** Current hypothesis for the ongoing utterance. */
    fun currentText(): String
    /** Starts a new utterance on the same stream. */
    fun reset()
}
