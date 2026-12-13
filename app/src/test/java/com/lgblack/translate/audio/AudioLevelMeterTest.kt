package com.lgblack.translate.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class AudioLevelMeterTest {

    @Test fun silenceIsFloor() {
        val level = AudioLevelMeter.measure(ShortArray(320))
        assertEquals(AudioLevel.SILENCE_DB, level.rmsDbfs, 0.001f)
        assertEquals(0f, level.normalized, 0.0001f)
    }

    @Test fun fullScaleSquareWaveIsZeroDb() {
        val pcm = ShortArray(320) { if (it % 2 == 0) Short.MAX_VALUE else Short.MIN_VALUE }
        val level = AudioLevelMeter.measure(pcm)
        assertEquals(0f, level.rmsDbfs, 0.01f)
        assertEquals(0f, level.peakDbfs, 0.01f)
        assertEquals(1f, level.normalized, 0.001f)
    }

    @Test fun halfScaleSineIsAboutMinus9Db() {
        // Sine RMS = A/√2 → 20·log10(0.5/√2) ≈ −9.03 dBFS
        val pcm = ShortArray(1600) { (16384 * sin(2 * PI * 440 * it / 16000)).toInt().toShort() }
        val level = AudioLevelMeter.measure(pcm)
        assertEquals(-9.03f, level.rmsDbfs, 0.1f)
        assertEquals(-6.02f, level.peakDbfs, 0.1f)
    }

    @Test fun respectsCount() {
        val pcm = ShortArray(320) { 10000 }
        val partial = AudioLevelMeter.measure(pcm, 0)
        assertEquals(AudioLevel.SILENCE_DB, partial.rmsDbfs, 0.001f)
        assertTrue(AudioLevelMeter.measure(pcm, 10).rmsDbfs > -12f)
    }

    @Test fun normalizeClampsToMeterRange() {
        assertEquals(0f, AudioLevel.normalize(-80f), 0f)
        assertEquals(0.5f, AudioLevel.normalize(-30f), 0.0001f)
        assertEquals(1f, AudioLevel.normalize(3f), 0f)
    }

    @Test fun samplesPerFrameFor20msAt16k() {
        assertEquals(320, AudioCaptureConfig().samplesPerFrame)
    }
}
