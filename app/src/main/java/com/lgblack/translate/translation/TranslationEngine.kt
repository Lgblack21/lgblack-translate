package com.lgblack.translate.translation

/**
 * Contract for context-aware English → Indonesian translation (Milestone 2).
 *
 * NOT IMPLEMENTED YET. The planned implementation calls the Worker's /v1/translate
 * endpoint, sending recent dialogue as [TranslationContext] so names, slang and gaming
 * terms stay consistent across lines.
 */
interface TranslationEngine {
    suspend fun translate(text: String, context: TranslationContext): TranslationResult
}

data class TranslationContext(
    val sourceLanguage: String = "en",
    val targetLanguage: String = "id",
    /** Previous source/target pairs, oldest first. */
    val history: List<Pair<String, String>> = emptyList(),
    /** e.g. "game", "movie", "tv" — lets the model pick register and terminology. */
    val domain: String = "game",
    /** Glossary of fixed translations (character names, item names...). */
    val glossary: Map<String, String> = emptyMap(),
)

data class TranslationResult(
    val text: String,
    val latencyMillis: Long,
    val provider: String,
)
