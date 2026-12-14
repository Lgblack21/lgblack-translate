package com.lgblack.translate.subtitle

/** One bilingual subtitle line. [translated] is null while translation is pending. */
data class SubtitleLine(
    val id: String,
    val source: String,
    val translated: String?,
    val timestampMillis: Long,
    val origin: Origin,
    /** Time from end-of-utterance detection to the translation being ready. */
    val latencyMillis: Long? = null,
    val translationFailed: Boolean = false,
    /** Which engine produced [translated]: [PROVIDER_MLKIT] or [PROVIDER_CLOUD]. */
    val provider: String? = null,
    /** True while a better cloud (Claude) translation has been requested for this line. */
    val awaitingCloud: Boolean = false,
) {
    companion object {
        const val PROVIDER_MLKIT = "mlkit"
        const val PROVIDER_CLOUD = "claude"
    }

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
    /** Seconds a finished subtitle stays visible; 0 = until the next line (see SubtitleAutoHide). */
    val autoHideSeconds: Int = 4,
) {
    companion object {
        const val MAX_AUTO_HIDE_SECONDS = 15
        const val MIN_FONT_SP = 14
        const val MAX_FONT_SP = 64
    }
}
