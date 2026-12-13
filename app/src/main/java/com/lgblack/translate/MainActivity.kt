package com.lgblack.translate

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lgblack.translate.audio.CaptureState
import com.lgblack.translate.settings.AppSettings
import com.lgblack.translate.ui.LocalAppContainer
import com.lgblack.translate.ui.navigation.AppScaffold
import com.lgblack.translate.ui.theme.LGBlackTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as LGBlackApp).container

        setContent {
            val capture by container.audioEngine.state.collectAsStateWithLifecycle()
            val settings by container.settings.settings.collectAsStateWithLifecycle(AppSettings())
            val keepOn = settings.keepScreenOn && capture is CaptureState.Running

            // Keep the tablet awake while subtitles are live.
            DisposableEffect(keepOn) {
                if (keepOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                onDispose { }
            }

            CompositionLocalProvider(LocalAppContainer provides container) {
                LGBlackTheme { AppScaffold() }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Milestone 1 captures only while visible (no foreground service yet), so release the
        // microphone when the app leaves the screen. Android 14 would block background mic access anyway.
        if (!isChangingConfigurations) (application as LGBlackApp).container.session.stop()
    }
}
