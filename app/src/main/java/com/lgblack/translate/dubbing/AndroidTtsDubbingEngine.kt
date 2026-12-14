package com.lgblack.translate.dubbing

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.lgblack.translate.core.AppLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

sealed interface TtsState {
    data object Initializing : TtsState
    data class Ready(val indonesianAvailable: Boolean, val engine: String) : TtsState
    data class Unavailable(val message: String) : TtsState
}

/**
 * Indonesian dubbing with the device's Text-to-Speech engine (Samsung or Google TTS).
 * Offline voices work without internet; "network" voices need a connection.
 */
class AndroidTtsDubbingEngine(context: Context) : DubbingEngine {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val pending = AtomicInteger(0)

    private val _state = MutableStateFlow<TtsState>(TtsState.Initializing)
    val state: StateFlow<TtsState> = _state.asStateFlow()

    private val _speaking = MutableStateFlow(false)
    val speaking: StateFlow<Boolean> = _speaking.asStateFlow()

    @Volatile var duckOtherAudio: Boolean = true

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        .build()
    private var hasFocus = false

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        if (status == TextToSpeech.SUCCESS) onReady() else {
            AppLog.e(TAG, "TTS init failed: $status")
            _state.value = TtsState.Unavailable("Mesin Text-to-Speech tidak tersedia di perangkat ini.")
        }
    }

    val pendingCount: Int get() = pending.get()

    private fun onReady() {
        tts.setAudioAttributes(attributes)
        val r = tts.setLanguage(INDONESIAN)
        val ok = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { _speaking.value = true }
            override fun onDone(utteranceId: String?) = finished()
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = finished()
            override fun onError(utteranceId: String?, errorCode: Int) = finished()
            override fun onStop(utteranceId: String?, interrupted: Boolean) = finished()
        })
        _state.value = TtsState.Ready(ok, tts.defaultEngine.orEmpty())
        AppLog.i(TAG, "TTS ready (engine=${tts.defaultEngine}, id-ID=${if (ok) "ok" else "missing ($r)"})")
    }

    private fun finished() {
        if (pending.decrementAndGet() <= 0) {
            pending.set(0)
            _speaking.value = false
            releaseFocus()
        }
    }

    override suspend fun availableVoices(): List<DubbingVoice> {
        if (_state.value !is TtsState.Ready) return emptyList()
        return (tts.voices ?: emptySet())
            .filter { it.locale.language == "id" || it.locale.language == "in" }
            .sortedWith(compareBy({ it.isNetworkConnectionRequired }, { -it.quality }, { it.name }))
            .map { DubbingVoice(it.name, prettyName(it.name), it.isNetworkConnectionRequired, it.quality) }
    }

    fun configure(voiceName: String, rate: Float, pitch: Float) {
        if (_state.value !is TtsState.Ready) return
        tts.setSpeechRate(rate)
        tts.setPitch(pitch)
        val voice = tts.voices?.firstOrNull { it.name == voiceName }
        if (voice != null) tts.voice = voice else tts.setLanguage(INDONESIAN)
    }

    override fun speak(text: String, utteranceId: String, flush: Boolean) {
        if (_state.value !is TtsState.Ready) return
        if (flush) { tts.stop(); pending.set(0) }
        if (duckOtherAudio && !hasFocus) {
            hasFocus = audioManager.requestAudioFocus(focusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
        pending.incrementAndGet()
        val r = tts.speak(text, if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, Bundle(), utteranceId)
        if (r != TextToSpeech.SUCCESS) { AppLog.w(TAG, "speak() failed: $r"); finished() }
    }

    override fun stop() {
        tts.stop()
        pending.set(0)
        _speaking.value = false
        releaseFocus()
    }

    private fun releaseFocus() {
        if (hasFocus) { audioManager.abandonAudioFocusRequest(focusRequest); hasFocus = false }
    }

    fun shutdown() { stop(); tts.shutdown() }

    companion object {
        private const val TAG = "Dubbing"
        val INDONESIAN: Locale = Locale.forLanguageTag("id-ID")

        /**
         * Short UI names: "id-id-x-idd-local" → "IDD (offline)", "id-ID-SMTf00" → "SMTF00".
         */
        fun prettyName(name: String): String {
            val n = name.lowercase()
            val kind = when {
                n.endsWith("-local") -> " (offline)"
                n.endsWith("-network") -> " (online)"
                else -> ""
            }
            val core = n.removeSuffix("-local").removeSuffix("-network")
                .replace(Regex("^(id|in)[-_](id)[-_]?"), "")
                .removePrefix("x-")
                .uppercase()
            return if (core.isBlank()) name else core + kind
        }
    }
}
