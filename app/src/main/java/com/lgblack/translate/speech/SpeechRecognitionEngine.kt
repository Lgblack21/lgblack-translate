package com.lgblack.translate.speech

import com.lgblack.translate.audio.AudioFrame
import kotlinx.coroutines.flow.Flow

/** Contract for streaming English speech recognition. */
interface SpeechRecognitionEngine {
    /** Consumes audio frames and emits partial / final transcript events. */
    fun transcribe(frames: Flow<AudioFrame>): Flow<TranscriptEvent>
}

sealed interface TranscriptEvent {
    /** Unstable hypothesis for the utterance [utteranceId]; replaced by later events. */
    data class Partial(val utteranceId: String, val text: String) : TranscriptEvent

    /**
     * Final, punctuated utterance. Each [utteranceId] is finalised at most once (dedup key).
     * Times are System.nanoTime() of the first frame containing text and of the frame on which
     * the end of the utterance was detected.
     */
    data class Final(
        val utteranceId: String,
        val text: String,
        val audioStartNanos: Long,
        val audioEndNanos: Long,
    ) : TranscriptEvent

    data class Failure(val message: String, val recoverable: Boolean) : TranscriptEvent
}
