package com.lgblack.translate.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.lgblack.translate.AppContainer

val LocalAppContainer = staticCompositionLocalOf<AppContainer> {
    error("AppContainer not provided")
}
