package com.lgblack.translate.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object LGColors {
    val Black = Color(0xFF07090A)
    val Surface = Color(0xFF0F1315)
    val SurfaceHigh = Color(0xFF161C1F)
    val SurfaceHighest = Color(0xFF1E2629)
    val Outline = Color(0xFF2A3438)
    val Green = Color(0xFF00E58A)
    val GreenSoft = Color(0xFF7FF2C3)
    val GreenDim = Color(0xFF0B3D2A)
    val Amber = Color(0xFFFFC857)
    val Red = Color(0xFFFF5C6C)
    val TextPrimary = Color(0xFFF2F5F4)
    val TextSecondary = Color(0xFF9AA7A3)
}

private val scheme = darkColorScheme(
    primary = LGColors.Green,
    onPrimary = LGColors.Black,
    primaryContainer = LGColors.GreenDim,
    onPrimaryContainer = LGColors.GreenSoft,
    secondary = LGColors.GreenSoft,
    onSecondary = LGColors.Black,
    background = LGColors.Black,
    onBackground = LGColors.TextPrimary,
    surface = LGColors.Surface,
    onSurface = LGColors.TextPrimary,
    surfaceVariant = LGColors.SurfaceHigh,
    onSurfaceVariant = LGColors.TextSecondary,
    surfaceContainer = LGColors.SurfaceHigh,
    surfaceContainerHigh = LGColors.SurfaceHighest,
    surfaceContainerLow = LGColors.Surface,
    outline = LGColors.Outline,
    outlineVariant = LGColors.Outline,
    error = LGColors.Red,
    onError = LGColors.Black,
)

private val base = Typography()
private val typography = Typography(
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.3.sp),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 1.2.sp,
    ),
)

@Composable
fun LGBlackTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
