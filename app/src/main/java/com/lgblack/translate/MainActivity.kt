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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.lgblack.translate.audio.CaptureState
import com.lgblack.translate.output.display.ExternalDisplayController
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.lgblack.translate.settings.AppSettings
import com.lgblack.translate.ui.LocalAppContainer
import com.lgblack.translate.ui.navigation.AppScaffold
import com.lgblack.translate.ui.theme.LGBlackTheme

class MainActivity : ComponentActivity() {
    private lateinit var externalDisplay: ExternalDisplayController

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as LGBlackApp).container

        // Milestone 4: mirror the subtitles onto a secondary (presentation) display when present.
        externalDisplay = ExternalDisplayController(this)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { container.settings.settings.map { it.output.externalDisplay }.distinctUntilChanged().collect(externalDisplay::setEnabled) }
                launch { container.outputs.snapshot.collect(externalDisplay::show) }
                launch { externalDisplay.activeDisplay.collect { container.outputs.externalDisplayName.value = it } }
            }
        }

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

    override fun onStart() {
        super.onStart()
        externalDisplay.onStart()
    }

    override fun onStop() {
        externalDisplay.onStop()
        super.onStop()
        // Milestone 1 captures only while visible (no foreground service yet), so release the
        // microphone when the app leaves the screen. Android 14 would block background mic access anyway.
        if (!isChangingConfigurations) (application as LGBlackApp).container.session.stop()
    }
}
