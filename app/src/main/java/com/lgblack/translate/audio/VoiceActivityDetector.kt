package com.lgblack.translate.audio

/**
 * Lightweight energy-based voice activity detector.
 *
 * Noise floor = minimum frame level over a sliding window (~3 s, "minimum statistics").
 * Natural speech always contains short pauses, so the minimum stays near the real background
 * level while someone talks; a constant noise (fan, AC, TV hum) fills the whole window and
 * becomes the new floor instead of being mistaken for endless speech.
 *
 * A frame is "loud" when it is [thresholdDb] above the floor. [attackFrames] consecutive loud
 * frames start speech; [hangoverFrames] quiet frames end it, so pauses between words don't
 * split an utterance.
 *
 * Intentionally simple (no ML model): good enough to gate uploads and drive the UI indicator.
 * Milestone 2 can swap in a neural VAD behind the same API.
 */
class VoiceActivityDetector(
    private val thresholdDb: Float = 12f,
    private val minSpeechDb: Float = -50f,
    private val attackFrames: Int = 2,
    private val hangoverFrames: Int = 15, // 15 × 20 ms = 300 ms
    private val windowFrames: Int = 150,  // 150 × 20 ms = 3 s
    private val initialNoiseFloorDb: Float = -60f,
) {
    private val window = FloatArray(windowFrames) { initialNoiseFloorDb }
    private var cursor = 0

    var noiseFloorDb: Float = initialNoiseFloorDb
        private set
    var isSpeech: Boolean = false
        private set

    private var loudRun = 0
    private var quietRun = 0

    /** Feed one frame's RMS level; returns whether this frame is considered speech. */
    fun process(rmsDb: Float): Boolean {
        window[cursor] = rmsDb
        cursor = (cursor + 1) % windowFrames
        noiseFloorDb = window.min().coerceIn(AudioLevel.SILENCE_DB, -10f)

        val loud = rmsDb > noiseFloorDb + thresholdDb && rmsDb > minSpeechDb
        if (loud) {
            loudRun++
            quietRun = 0
            if (loudRun >= attackFrames) isSpeech = true
        } else {
            loudRun = 0
            quietRun++
            if (quietRun > hangoverFrames) isSpeech = false
        }
        return isSpeech
    }

    fun reset() {
        window.fill(initialNoiseFloorDb)
        cursor = 0
        noiseFloorDb = initialNoiseFloorDb
        isSpeech = false
        loudRun = 0
        quietRun = 0
    }
}
