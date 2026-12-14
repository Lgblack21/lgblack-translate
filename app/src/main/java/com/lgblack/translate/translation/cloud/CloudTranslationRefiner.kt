package com.lgblack.translate.translation.cloud

import com.lgblack.translate.core.AppLog
import com.lgblack.translate.settings.CloudAiSettings
import com.lgblack.translate.subtitle.SubtitleHistoryRepository
import com.lgblack.translate.subtitle.SubtitleLine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CloudStatus(
    val enabled: Boolean = false,
    val configured: Boolean = false,
    val busy: Boolean = false,
    val translatedLines: Int = 0,
    val requests: Int = 0,
    /** Average time from the line appearing (with ML Kit text) to Claude's text replacing it. */
    val averageMillis: Long? = null,
    val lastError: String? = null,
    /** While > now, new lines are not sent (after an error) — ML Kit text is kept. */
    val pausedUntilMillis: Long = 0,
)

/**
 * "ML Kit first, Claude better": every subtitle line is shown at once with the offline ML Kit
 * translation. If cloud AI is on, lines are flagged [SubtitleLine.awaitingCloud]; this class
 * collects them into small batches (one request in flight; lines arriving meanwhile join the
 * next batch), sends them with recent context to the gateway, and replaces the text with Claude's.
 *
 * Any failure keeps the ML Kit text, clears the flag and pauses cloud requests for a while,
 * so subtitles never stall. Lines that waited too long are left with ML Kit.
 */
class CloudTranslationRefiner(
    private val history: SubtitleHistoryRepository,
    private val translator: CloudBatchTranslator,
    settings: Flow<CloudAiSettings>,
    gatewayUrl: Flow<String>,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val batchWindowMs: Long = 250,
    private val maxBatch: Int = 6,
    private val maxWaitMs: Long = 10_000,
    private val pauseAfterErrorMs: Long = 30_000,
    private val contextSize: Int = 6,
) {
    private val _status = MutableStateFlow(CloudStatus())
    val status: StateFlow<CloudStatus> = _status.asStateFlow()

    @Volatile private var enabled = false
    @Volatile private var configured = false
    private val context = ArrayDeque<Pair<String, String>>()
    private var totalMillis = 0L

    init {
        scope.launch {
            combine(settings, gatewayUrl) { s, url -> s to url }.collect { (s, url) ->
                enabled = s.enabled
                configured = url.trim().startsWith("https://") && s.appToken.isNotBlank()
                publish()
            }
        }
        scope.launch { loop() }
    }

    private fun publish() = _status.update { it.copy(enabled = enabled, configured = configured) }

    /** Called when a line is added: should it wait for a cloud translation? */
    fun shouldRefine(): Boolean = enabled && configured && clock() >= _status.value.pausedUntilMillis

    private suspend fun loop() {
        while (true) {
            history.lines.first { lines -> lines.any { it.awaitingCloud } }
            if (batchWindowMs > 0) delay(batchWindowMs) // let lines of the same sentence join
            val now = clock()
            val pending = history.lines.value.filter { it.awaitingCloud }.asReversed() // oldest first
            val (stale, fresh) = pending.partition { now - it.timestampMillis > maxWaitMs }
            stale.forEach { release(it.id) }
            if (!shouldRefine()) { fresh.forEach { release(it.id) }; continue }
            val batch = fresh.take(maxBatch)
            if (batch.isEmpty()) continue
            send(batch)
        }
    }

    private suspend fun send(batch: List<SubtitleLine>) {
        _status.update { it.copy(busy = true) }
        try {
            val result = translator.translate(batch.map { it.source }, context.toList())
            if (result.size != batch.size) throw GatewayException("Jawaban AI tidak lengkap")
            val done = clock()
            batch.zip(result).forEach { (line, text) ->
                history.update(line.id) {
                    it.copy(translated = text, provider = SubtitleLine.PROVIDER_CLOUD, awaitingCloud = false, translationFailed = false)
                }
                context.addLast(line.source to text)
                totalMillis += done - line.timestampMillis
            }
            while (context.size > contextSize) context.removeFirst()
            _status.update {
                val n = it.translatedLines + batch.size
                it.copy(busy = false, translatedLines = n, requests = it.requests + 1, averageMillis = totalMillis / n, lastError = null)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = (e as? GatewayException)?.message ?: "AI cloud gagal: ${e.javaClass.simpleName}"
            AppLog.w(TAG, "Cloud batch of ${batch.size} failed: $message")
            batch.forEach { release(it.id) }
            // Clear every other waiting line too: they would hit the same problem.
            history.lines.value.filter { it.awaitingCloud }.forEach { release(it.id) }
            _status.update { it.copy(busy = false, lastError = message, pausedUntilMillis = clock() + pauseAfterErrorMs) }
        }
    }

    /** Give up on the cloud for this line: keep (or, if ML Kit failed, keep failed) its current text. */
    private fun release(id: String) {
        history.update(id) { it.copy(awaitingCloud = false) }
    }

    /** Lets the user retry right away after fixing settings. */
    fun clearPause() = _status.update { it.copy(pausedUntilMillis = 0, lastError = null) }

    private companion object { const val TAG = "CloudAI" }
}
