package com.lgblack.translate.dubbing

/**
 * Contract for Indonesian voice dubbing (Milestone 5).
 * NOT IMPLEMENTED YET. Planned backends: Android TextToSpeech (offline, id-ID) and a
 * Worker-proxied cloud TTS voice.
 */
interface DubbingEngine {
    suspend fun availableVoices(): List<DubbingVoice>
    suspend fun speak(text: String, voice: DubbingVoice, speechRate: Float = 1.0f)
    fun stop()
}

data class DubbingVoice(val id: String, val displayName: String, val isNetwork: Boolean)
