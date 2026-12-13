package com.lgblack.translate.audio

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/** Measured loudness of a frame, in dBFS (0 = full scale, more negative = quieter). */
data class AudioLevel(
    val rmsDbfs: Float,
    val peakDbfs: Float,
) {
    /** 0..1 for UI meters, mapping [METER_FLOOR_DB]..0 dBFS linearly. */
    val normalized: Float get() = normalize(rmsDbfs)
    val normalizedPeak: Float get() = normalize(peakDbfs)

    companion object {
        const val SILENCE_DB = -90f
        const val METER_FLOOR_DB = -60f
        val SILENT = AudioLevel(SILENCE_DB, SILENCE_DB)

        fun normalize(db: Float): Float =
            ((db - METER_FLOOR_DB) / -METER_FLOOR_DB).coerceIn(0f, 1f)
    }
}

/** Pure functions for analysing PCM16 buffers. Kept Android-free so they are unit-tested. */
object AudioLevelMeter {
    private const val FULL_SCALE = 32768.0

    fun measure(pcm: ShortArray, count: Int = pcm.size): AudioLevel {
        if (count <= 0) return AudioLevel.SILENT
        var sumSquares = 0.0
        var peak = 0
        for (i in 0 until count) {
            val s = pcm[i].toInt()
            sumSquares += s.toDouble() * s
            peak = max(peak, abs(s))
        }
        val rms = sqrt(sumSquares / count)
        return AudioLevel(rmsDbfs = toDb(rms), peakDbfs = toDb(peak.toDouble()))
    }

    fun toDb(amplitude: Double): Float {
        if (amplitude <= 0.0) return AudioLevel.SILENCE_DB
        return (20.0 * log10(amplitude / FULL_SCALE)).toFloat().coerceIn(AudioLevel.SILENCE_DB, 0f)
    }
}
