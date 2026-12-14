package com.lgblack.translate.output

import com.lgblack.translate.core.AppLog
import com.lgblack.translate.output.web.NetworkAddresses
import com.lgblack.translate.output.web.WebSubtitleServer
import com.lgblack.translate.session.SubtitlePipeline
import com.lgblack.translate.settings.AppSettings
import com.lgblack.translate.subtitle.SubtitleLine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

data class WebOutputState(
    val running: Boolean = false,
    val urls: List<String> = emptyList(),
    val clients: Int = 0,
    val error: String? = null,
)

/**
 * Milestone 4: keeps every subtitle output in sync. The tablet UI, the external-display
 * presentation and the TV browser page all render the same [snapshot].
 */
class OutputManager(
    /** Lines currently on screen, newest first (already auto-hidden, see SubtitleAutoHide). */
    onScreen: Flow<List<SubtitleLine>>,
    pipeline: SubtitlePipeline,
    settings: Flow<AppSettings>,
    private val scope: CoroutineScope,
) {
    private val seq = AtomicLong(0)

    val snapshot: StateFlow<SubtitleSnapshot> = combine(onScreen, pipeline.partialText, settings) { lines, partial, s ->
        val latest = lines.firstOrNull()
        SubtitleSnapshot(
            seq = seq.incrementAndGet(),
            source = latest?.source.orEmpty(),
            translated = latest?.translated ?: if (latest?.translationFailed == true) "" else if (latest != null) "…" else "",
            partial = partial,
            style = s.subtitleStyle,
        )
    }.stateIn(scope, SharingStarted.Eagerly, SubtitleSnapshot())

    /** Name of the external display currently showing subtitles (set by MainActivity). */
    val externalDisplayName = MutableStateFlow<String?>(null)

    private val _web = MutableStateFlow(WebOutputState())
    val web: StateFlow<WebOutputState> = _web.asStateFlow()
    private var server: WebSubtitleServer? = null

    init {
        scope.launch {
            settings.map { it.output.webServer to it.output.webPort }.distinctUntilChanged().collect { (enabled, port) ->
                stopWeb()
                if (enabled) startWeb(port)
            }
        }
        scope.launch { snapshot.collect { snap -> server?.let { s -> withContext(Dispatchers.IO) { s.publish(snap) } } } }
    }

    private suspend fun startWeb(port: Int) {
        val s = WebSubtitleServer(port, onClientsChanged = { n -> _web.value = _web.value.copy(clients = n) })
        try {
            withContext(Dispatchers.IO) { s.start(); s.publish(snapshot.value) }
            server = s
            _web.value = WebOutputState(running = true, urls = NetworkAddresses.lanIpv4().map { "http://$it:$port" })
        } catch (e: Exception) {
            AppLog.e("Output", "Web server failed on port $port", e)
            _web.value = WebOutputState(error = "Port $port tidak bisa dipakai: ${e.message}")
        }
    }

    private suspend fun stopWeb() {
        server?.let { s -> withContext(Dispatchers.IO) { s.stop() } }
        server = null
        _web.value = WebOutputState()
    }

    /** Re-reads the tablet's IP addresses (e.g. after joining another Wi-Fi). */
    fun refreshUrls() {
        val port = server?.localPort ?: return
        _web.value = _web.value.copy(urls = NetworkAddresses.lanIpv4().map { "http://$it:$port" })
    }
}
