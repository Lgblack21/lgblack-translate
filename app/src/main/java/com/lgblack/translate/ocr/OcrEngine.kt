package com.lgblack.translate.ocr

import android.graphics.Bitmap
import android.graphics.Rect

/**
 * Contract for on-screen / video-frame text recognition (Milestone 3, ML Kit).
 * NOT IMPLEMENTED YET.
 */
interface OcrEngine {
    suspend fun recognize(frame: Bitmap, regionOfInterest: Rect? = null): List<OcrTextBlock>
}

data class OcrTextBlock(val text: String, val bounds: Rect, val confidence: Float?)
