package com.sagedial.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightEarthSageScheme = lightColorScheme(
    primary = SagePrimaryLight,
    onPrimary = OnSagePrimaryLight,
    primaryContainer = SagePrimaryContainerLight,
    onPrimaryContainer = OnSagePrimaryContainerLight,
    secondary = ClaySecondaryLight,
    onSecondary = OnClaySecondaryLight,
    secondaryContainer = ClaySecondaryContainerLight,
    onSecondaryContainer = OnClaySecondaryContainerLight,
    tertiary = OchreTertiaryLight,
    onTertiary = OnOchreTertiaryLight,
    tertiaryContainer = OchreTertiaryContainerLight,
    onTertiaryContainer = OnOchreTertiaryContainerLight,
    background = LinenBackgroundLight,
    onBackground = EspressoTextLight,
    surface = CreamSurfaceLight,
    onSurface = EspressoTextLight,
    surfaceVariant = OatSurfaceVariantLight,
    onSurfaceVariant = UmberTextSecondaryLight,
    outline = PebbleOutlineLight,
    outlineVariant = PebbleOutlineVariantLight,
    surfaceContainerLowest = SurfaceContainerLowestLight,
    surfaceContainerLow = SurfaceContainerLowLight,
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    surfaceContainerHighest = SurfaceContainerHighestLight,
    error = MutedTerracottaErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight
)

private val DarkEarthSageScheme = darkColorScheme(
    primary = SagePrimaryDark,
    onPrimary = OnSagePrimaryDark,
    primaryContainer = SagePrimaryContainerDark,
    onPrimaryContainer = OnSagePrimaryContainerDark,
    secondary = ClaySecondaryDark,
    onSecondary = OnClaySecondaryDark,
    secondaryContainer = ClaySecondaryContainerDark,
    onSecondaryContainer = OnClaySecondaryContainerDark,
    tertiary = OchreTertiaryDark,
    onTertiary = OnOchreTertiaryDark,
    tertiaryContainer = OchreTertiaryContainerDark,
    onTertiaryContainer = OnOchreTertiaryContainerDark,
    background = PineBackgroundDark,
    onBackground = ParchmentTextDark,
    surface = ForestSurfaceDark,
    onSurface = ParchmentTextDark,
    surfaceVariant = MossSurfaceVariantDark,
    onSurfaceVariant = TaupeTextSecondaryDark,
    outline = MossOutlineDark,
    outlineVariant = MossOutlineVariantDark,
    surfaceContainerLowest = SurfaceContainerLowestDark,
    surfaceContainerLow = SurfaceContainerLowDark,
    surfaceContainer = SurfaceContainerDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    surfaceContainerHighest = SurfaceContainerHighestDark,
    error = MutedTerracottaErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark
)

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

@Composable
fun SageDialTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    useDynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = when {
        useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkEarthSageScheme
        else -> LightEarthSageScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SageDialTypography,
        content = content
    )
}
