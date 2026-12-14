package com.lgblack.translate.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lgblack.translate.subtitle.SubtitlePosition
import com.lgblack.translate.subtitle.SubtitleStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "lgblack_settings")

data class AppSettings(
    val subtitleStyle: SubtitleStyle = SubtitleStyle(),
    /** Cloudflare Worker base URL, e.g. https://lgblack-gateway.<you>.workers.dev. */
    val gatewayUrl: String = "",
    val cloud: CloudAiSettings = CloudAiSettings(),
    val keepScreenOn: Boolean = true,
    val output: OutputSettings = OutputSettings(),
    val dubbing: DubbingSettings = DubbingSettings(),
    /** OCR looks for subtitles below this fraction of the frame height (0.55 = bottom 45 %). */
    val ocrRegionTop: Float = 0.55f,
)

/**
 * Optional cloud AI (Claude Haiku via the Cloudflare gateway). ML Kit stays the instant,
 * offline translation; Claude replaces it when its answer arrives.
 * [appToken] is the gateway's APP_TOKEN — not a provider API key (those never leave Cloudflare).
 */
data class CloudAiSettings(
    val enabled: Boolean = false,
    val appToken: String = "",
)

/** Milestone 4: where else subtitles are shown. */
data class OutputSettings(
    val externalDisplay: Boolean = true,
    val webServer: Boolean = false,
    val webPort: Int = 8765,
)

/** Milestone 5: Indonesian voice dubbing. */
data class DubbingSettings(
    val enabled: Boolean = false,
    /** Android TTS voice name; empty = engine default for id-ID. */
    val voiceName: String = "",
    val speechRate: Float = 1.1f,
    val pitch: Float = 1.0f,
    /** Lower other apps' audio on the tablet while speaking. */
    val duckOtherAudio: Boolean = true,
    /** Feed silence to speech recognition while the dub plays, so the mic does not hear it. */
    val muteRecognitionWhileSpeaking: Boolean = true,
)

/**
 * Persists user preferences with Jetpack DataStore.
 * Note: no API keys are stored here — provider keys live only in the Cloudflare Worker.
 */
class SettingsRepository(private val context: Context) {

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            subtitleStyle = SubtitleStyle(
                sourceFontSp = p[SOURCE_FONT] ?: SubtitleStyle().sourceFontSp,
                translatedFontSp = p[TRANSLATED_FONT] ?: SubtitleStyle().translatedFontSp,
                backgroundOpacity = p[BG_OPACITY] ?: SubtitleStyle().backgroundOpacity,
                position = p[POSITION]?.let { runCatching { SubtitlePosition.valueOf(it) }.getOrNull() }
                    ?: SubtitlePosition.BOTTOM,
                showSource = p[SHOW_SOURCE] ?: true,
                autoHideSeconds = p[AUTO_HIDE] ?: SubtitleStyle().autoHideSeconds,
            ),
            gatewayUrl = p[GATEWAY_URL].orEmpty(),
            keepScreenOn = p[KEEP_SCREEN_ON] ?: true,
            cloud = CloudAiSettings(
                enabled = p[CLOUD_ENABLED] ?: false,
                appToken = p[CLOUD_TOKEN].orEmpty(),
            ),
            output = OutputSettings(
                externalDisplay = p[OUT_EXTERNAL] ?: true,
                webServer = p[OUT_WEB] ?: false,
                webPort = p[OUT_WEB_PORT] ?: 8765,
            ),
            dubbing = DubbingSettings(
                enabled = p[DUB_ENABLED] ?: false,
                voiceName = p[DUB_VOICE].orEmpty(),
                speechRate = p[DUB_RATE] ?: 1.1f,
                pitch = p[DUB_PITCH] ?: 1.0f,
                duckOtherAudio = p[DUB_DUCK] ?: true,
                muteRecognitionWhileSpeaking = p[DUB_MUTE_ASR] ?: true,
            ),
            ocrRegionTop = p[OCR_TOP] ?: 0.55f,
        )
    }

    suspend fun updateOutput(o: OutputSettings) = context.dataStore.edit { p ->
        p[OUT_EXTERNAL] = o.externalDisplay
        p[OUT_WEB] = o.webServer
        p[OUT_WEB_PORT] = o.webPort.coerceIn(1024, 65535)
    }

    suspend fun updateDubbing(d: DubbingSettings) = context.dataStore.edit { p ->
        p[DUB_ENABLED] = d.enabled
        p[DUB_VOICE] = d.voiceName
        p[DUB_RATE] = d.speechRate.coerceIn(0.5f, 2.0f)
        p[DUB_PITCH] = d.pitch.coerceIn(0.5f, 2.0f)
        p[DUB_DUCK] = d.duckOtherAudio
        p[DUB_MUTE_ASR] = d.muteRecognitionWhileSpeaking
    }

    suspend fun setOcrRegionTop(v: Float) = context.dataStore.edit { it[OCR_TOP] = v.coerceIn(0f, 0.9f) }

    suspend fun updateSubtitleStyle(style: SubtitleStyle) = context.dataStore.edit { p ->
        p[SOURCE_FONT] = style.sourceFontSp.coerceIn(SubtitleStyle.MIN_FONT_SP, SubtitleStyle.MAX_FONT_SP)
        p[TRANSLATED_FONT] = style.translatedFontSp.coerceIn(SubtitleStyle.MIN_FONT_SP, SubtitleStyle.MAX_FONT_SP)
        p[BG_OPACITY] = style.backgroundOpacity.coerceIn(0f, 1f)
        p[POSITION] = style.position.name
        p[SHOW_SOURCE] = style.showSource
        p[AUTO_HIDE] = style.autoHideSeconds.coerceIn(0, SubtitleStyle.MAX_AUTO_HIDE_SECONDS)
    }

    suspend fun setGatewayUrl(url: String) = context.dataStore.edit { it[GATEWAY_URL] = url.trim() }

    suspend fun setCloudEnabled(value: Boolean) = context.dataStore.edit { it[CLOUD_ENABLED] = value }

    suspend fun setAppToken(token: String) = context.dataStore.edit { it[CLOUD_TOKEN] = token.trim() }

    suspend fun setKeepScreenOn(value: Boolean) = context.dataStore.edit { it[KEEP_SCREEN_ON] = value }

    private companion object {
        val SOURCE_FONT = intPreferencesKey("subtitle_source_font")
        val TRANSLATED_FONT = intPreferencesKey("subtitle_translated_font")
        val BG_OPACITY = floatPreferencesKey("subtitle_bg_opacity")
        val POSITION = stringPreferencesKey("subtitle_position")
        val SHOW_SOURCE = booleanPreferencesKey("subtitle_show_source")
        val AUTO_HIDE = intPreferencesKey("subtitle_auto_hide_seconds")
        val GATEWAY_URL = stringPreferencesKey("gateway_url")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val OUT_EXTERNAL = booleanPreferencesKey("out_external_display")
        val OUT_WEB = booleanPreferencesKey("out_web_server")
        val OUT_WEB_PORT = intPreferencesKey("out_web_port")
        val DUB_ENABLED = booleanPreferencesKey("dub_enabled")
        val DUB_VOICE = stringPreferencesKey("dub_voice")
        val DUB_RATE = floatPreferencesKey("dub_rate")
        val DUB_PITCH = floatPreferencesKey("dub_pitch")
        val DUB_DUCK = booleanPreferencesKey("dub_duck")
        val DUB_MUTE_ASR = booleanPreferencesKey("dub_mute_asr")
        val OCR_TOP = floatPreferencesKey("ocr_region_top")
        val CLOUD_ENABLED = booleanPreferencesKey("cloud_enabled")
        val CLOUD_TOKEN = stringPreferencesKey("cloud_app_token")
    }
}

/** Basic validation used by the Settings screen; "Tes koneksi" checks real connectivity. */
fun isValidGatewayUrl(url: String): Boolean {
    val u = url.trim()
    if (u.isEmpty()) return true
    return u.startsWith("https://") && u.length > "https://".length && !u.contains(' ')
}

