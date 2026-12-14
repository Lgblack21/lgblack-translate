package com.lgblack.translate.translation

/**
 * Contract for English → Indonesian translation. Implementations:
 *  - [MlKitTranslationEngine]: offline, free (default).
 *  - Cloud: Claude Haiku via the Cloudflare gateway, applied as a batch upgrade by
 *    [com.lgblack.translate.translation.cloud.CloudTranslationRefiner].
 */
interface TranslationEngine {
    suspend fun translate(text: String, context: TranslationContext): TranslationResult
}

data class TranslationContext(
    val sourceLanguage: String = "en",
    val targetLanguage: String = "id",
    /** Previous source/target pairs, oldest first. Ignored by ML Kit, used by context-aware engines. */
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
