package com.lgblack.translate.speech

import com.lgblack.translate.audio.AudioFrame
import kotlinx.coroutines.flow.Flow

/**
 * Contract for streaming English speech recognition (Milestone 2).
 *
 * NOT IMPLEMENTED YET. The planned implementation streams [AudioFrame]s to the Cloudflare
 * Worker gateway over a WebSocket; the Worker forwards them to the configured provider
 * (e.g. OpenAI realtime transcription). No provider key ever lives in the app.
 */
interface SpeechRecognitionEngine {
    /** Consumes audio frames and emits partial / final transcript events. */
    fun transcribe(frames: Flow<AudioFrame>): Flow<TranscriptEvent>
}

sealed interface TranscriptEvent {
    /** Unstable hypothesis for the utterance [utteranceId]; replaced by later events. */
    data class Partial(val utteranceId: String, val text: String) : TranscriptEvent

    /** Final, punctuated sentence. Each [utteranceId] is finalised at most once (dedup key). */
    data class Final(
        val utteranceId: String,
        val text: String,
        val audioStartNanos: Long,
        val audioEndNanos: Long,
    ) : TranscriptEvent

    data class Failure(val message: String, val recoverable: Boolean) : TranscriptEvent
}
