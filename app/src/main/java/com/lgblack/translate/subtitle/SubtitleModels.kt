package com.lgblack.translate.subtitle

/** One bilingual subtitle line. [translated] is null while translation is pending. */
data class SubtitleLine(
    val id: String,
    val source: String,
    val translated: String?,
    val timestampMillis: Long,
    val origin: Origin,
    val latencyMillis: Long? = null,
) {
    enum class Origin { SPEECH, OCR }
}

enum class SubtitlePosition { TOP, CENTER, BOTTOM }

/** User-adjustable subtitle appearance; persisted by SettingsRepository. */
data class SubtitleStyle(
    val sourceFontSp: Int = 26,
    val translatedFontSp: Int = 34,
    val backgroundOpacity: Float = 0.75f,
    val position: SubtitlePosition = SubtitlePosition.BOTTOM,
    val showSource: Boolean = true,
) {
    companion object {
        const val MIN_FONT_SP = 14
        const val MAX_FONT_SP = 64
    }
}
