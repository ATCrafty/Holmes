package com.example.ui.theme

import android.provider.Settings
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val FuturisticDarkScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = Color(0xFF001C24),
    primaryContainer = CyanGlowContainer,
    onPrimaryContainer = CyanOnContainer,
    secondary = HyperViolet,
    onSecondary = Color.White,
    secondaryContainer = VioletContainer,
    onSecondaryContainer = Color(0xFFDDD6FE),
    tertiary = NeonMint,
    onTertiary = Color(0xFF002218),
    tertiaryContainer = NeonMintContainer,
    onTertiaryContainer = Color(0xFFA7FDE4),
    background = CyberVoid,
    onBackground = CyberIceText,
    surface = CyberDeepSurface,
    onSurface = CyberIceText,
    surfaceVariant = CyberGlassCard,
    onSurfaceVariant = CyberMutedText,
    surfaceContainerLowest = CyberVoid,
    surfaceContainerLow = CyberDeepSurface,
    surfaceContainer = CyberGlassCard,
    surfaceContainerHigh = CyberGlassElevated,
    outline = CyberGridOutline,
    outlineVariant = Color(0xFF1B2B4A),
    error = CyberAlertRed,
    onError = Color(0xFFFFE4E6),
    errorContainer = CyberAlertContainer,
    onErrorContainer = Color(0xFFFFD6DF),
)

private val FuturisticLightScheme = lightColorScheme(
    primary = DeepCyberCyan,
    onPrimary = Color.White,
    primaryContainer = DeepCyanContainer,
    onPrimaryContainer = DeepCyanOnContainer,
    secondary = Color(0xFF6D28D9),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEDE9FE),
    onSecondaryContainer = Color(0xFF2E1065),
    tertiary = Color(0xFF059669),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD1FAE5),
    onTertiaryContainer = Color(0xFF022C22),
    background = HoloIce,
    onBackground = HoloInk,
    surface = HoloSurface,
    onSurface = HoloInk,
    surfaceVariant = HoloCard,
    onSurfaceVariant = HoloMutedInk,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = HoloIce,
    surfaceContainer = HoloSurface,
    surfaceContainerHigh = Color(0xFFD6E5FA),
    outline = HoloOutline,
    outlineVariant = Color(0xFFDCE7F7),
    error = Color(0xFFBE123C),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
)

val SherlockShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
}

@Composable
fun SherlockHolmesTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) FuturisticDarkScheme else FuturisticLightScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SherlockTypography,
        shapes = SherlockShapes,
        content = content,
    )
}
