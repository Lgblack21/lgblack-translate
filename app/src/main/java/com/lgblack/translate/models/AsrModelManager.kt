package com.lgblack.translate.models

import com.lgblack.translate.core.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * Installs the speech model under `<filesDir>/models/<id>/`.
 * A model counts as installed only after every file was SHA-256-verified and the marker written.
 */
class AsrModelManager(
    filesDir: File,
    val spec: AsrModelSpec = AsrModelCatalog.DEFAULT,
    private val downloader: ModelDownloader = ModelDownloader(),
    private val scope: CoroutineScope,
) {
    val dir = File(filesDir, "models/${spec.id}")
    private val marker = File(dir, ".verified")

    private val _state = MutableStateFlow(if (isInstalled()) ModelState.Ready else ModelState.NotInstalled)
    val state: StateFlow<ModelState> = _state.asStateFlow()
    private var job: Job? = null

    fun fileOf(f: ModelFile) = File(dir, f.name)

    fun isInstalled(): Boolean =
        marker.isFile && spec.files.all { fileOf(it).length() == it.sizeBytes }

    fun download() {
        if (job?.isActive == true || isInstalled()) return
        job = scope.launch(Dispatchers.IO) {
            val total = spec.totalBytes.toFloat()
            var completed = 0L
            _state.value = ModelState.Downloading(0f)
            try {
                for (f in spec.files) {
                    downloader.download(spec.urlOf(f), fileOf(f), f.sizeBytes, f.sha256) { bytes ->
                        _state.value = ModelState.Downloading(((completed + bytes) / total).coerceIn(0f, 1f))
                    }
                    completed += f.sizeBytes
                }
                marker.writeText(spec.id)
                _state.value = ModelState.Ready
                AppLog.i(TAG, "ASR model ${spec.id} installed")
            } catch (e: kotlinx.coroutines.CancellationException) {
                _state.value = ModelState.NotInstalled
                throw e
            } catch (e: Exception) {
                AppLog.e(TAG, "ASR model download failed", e)
                _state.value = ModelState.Error(e.message ?: "Unduhan gagal")
            }
        }
    }

    fun cancelDownload() { job?.cancel() }

    fun delete() {
        job?.cancel()
        dir.deleteRecursively()
        _state.value = ModelState.NotInstalled
        AppLog.i(TAG, "ASR model ${spec.id} deleted")
    }

    private companion object { const val TAG = "AsrModel" }
}
