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
    /** Cloudflare Worker base URL, e.g. https://lgblack-gateway.<you>.workers.dev (Milestone 2). */
    val gatewayUrl: String = "",
    val keepScreenOn: Boolean = true,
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
            ),
            gatewayUrl = p[GATEWAY_URL].orEmpty(),
            keepScreenOn = p[KEEP_SCREEN_ON] ?: true,
        )
    }

    suspend fun updateSubtitleStyle(style: SubtitleStyle) = context.dataStore.edit { p ->
        p[SOURCE_FONT] = style.sourceFontSp.coerceIn(SubtitleStyle.MIN_FONT_SP, SubtitleStyle.MAX_FONT_SP)
        p[TRANSLATED_FONT] = style.translatedFontSp.coerceIn(SubtitleStyle.MIN_FONT_SP, SubtitleStyle.MAX_FONT_SP)
        p[BG_OPACITY] = style.backgroundOpacity.coerceIn(0f, 1f)
        p[POSITION] = style.position.name
        p[SHOW_SOURCE] = style.showSource
    }

    suspend fun setGatewayUrl(url: String) = context.dataStore.edit { it[GATEWAY_URL] = url.trim() }

    suspend fun setKeepScreenOn(value: Boolean) = context.dataStore.edit { it[KEEP_SCREEN_ON] = value }

    private companion object {
        val SOURCE_FONT = intPreferencesKey("subtitle_source_font")
        val TRANSLATED_FONT = intPreferencesKey("subtitle_translated_font")
        val BG_OPACITY = floatPreferencesKey("subtitle_bg_opacity")
        val POSITION = stringPreferencesKey("subtitle_position")
        val SHOW_SOURCE = booleanPreferencesKey("subtitle_show_source")
        val GATEWAY_URL = stringPreferencesKey("gateway_url")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
    }
}

/** Basic validation used by the Settings screen; real connectivity is checked in Milestone 2. */
fun isValidGatewayUrl(url: String): Boolean {
    val u = url.trim()
    if (u.isEmpty()) return true
    return u.startsWith("https://") && u.length > "https://".length && !u.contains(' ')
}

