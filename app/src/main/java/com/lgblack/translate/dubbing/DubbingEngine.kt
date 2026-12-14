package com.lgblack.translate.dubbing

/** Contract for Indonesian voice dubbing. Implemented by [AndroidTtsDubbingEngine]. */
interface DubbingEngine {
    suspend fun availableVoices(): List<DubbingVoice>
    /** Queues [text]; when [flush] is true anything still queued/speaking is dropped first. */
    fun speak(text: String, utteranceId: String, flush: Boolean)
    fun stop()
}

data class DubbingVoice(val id: String, val displayName: String, val isNetwork: Boolean, val quality: Int)
