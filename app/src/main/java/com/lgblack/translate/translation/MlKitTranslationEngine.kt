package com.lgblack.translate.translation

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.lgblack.translate.core.AppLog
import com.lgblack.translate.core.await
import com.lgblack.translate.models.ModelState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Offline English → Indonesian translation with Google ML Kit (free, on-device).
 * The Indonesian language pack (~30 MB) is downloaded once by Google Play services.
 * Limitation: each sentence is translated independently (no dialogue context).
 */
class MlKitTranslationEngine : TranslationEngine {
    private val translator = Translation.getClient(
        TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.ENGLISH)
            .setTargetLanguage(TranslateLanguage.INDONESIAN)
            .build()
    )
    private val modelManager = RemoteModelManager.getInstance()
    private val indonesian = TranslateRemoteModel.Builder(TranslateLanguage.INDONESIAN).build()

    private val _state = MutableStateFlow<ModelState>(ModelState.Checking)
    val modelState: StateFlow<ModelState> = _state.asStateFlow()

    suspend fun refreshModelState() {
        _state.value = try {
            if (modelManager.isModelDownloaded(indonesian).await()) ModelState.Ready else ModelState.NotInstalled
        } catch (e: Exception) {
            AppLog.e(TAG, "Model state check failed", e)
            ModelState.Error(e.message ?: "Google Play services tidak tersedia")
        }
    }

    suspend fun downloadModel() {
        _state.value = ModelState.Downloading(null) // ML Kit does not report progress
        _state.value = try {
            translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
            AppLog.i(TAG, "Indonesian model ready")
            ModelState.Ready
        } catch (e: Exception) {
            AppLog.e(TAG, "Model download failed", e)
            ModelState.Error(e.message ?: "Unduhan model terjemahan gagal")
        }
    }

    suspend fun deleteModel() {
        runCatching { modelManager.deleteDownloadedModel(indonesian).await() }
            .onFailure { AppLog.w(TAG, "Delete failed", it) }
        refreshModelState()
    }

    override suspend fun translate(text: String, context: TranslationContext): TranslationResult {
        val t0 = System.nanoTime()
        val out = translator.translate(text).await()
        return TranslationResult(out, (System.nanoTime() - t0) / 1_000_000, PROVIDER)
    }

    fun close() = translator.close()

    companion object {
        const val PROVIDER = "mlkit"
        private const val TAG = "MlKit"
    }
}
