package com.tudorEnterprises.bagofholding.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import com.google.accompanist.systemuicontroller.rememberSystemUiController

/** The one colour scheme: dark plum and gold (#170). There's no light theme and no wallpaper colours. */
private val AppColorScheme = darkColorScheme(
    primary = AppColors.Gold,
    onPrimary = AppColors.OnGold,
    primaryContainer = AppColors.GoldDim,
    onPrimaryContainer = AppColors.Gold,
    inversePrimary = AppColors.GoldDim,
    secondary = AppColors.Muted,
    onSecondary = AppColors.Background,
    secondaryContainer = AppColors.Border,
    onSecondaryContainer = AppColors.Text,
    tertiary = AppColors.Healthy,
    onTertiary = AppColors.Background,
    tertiaryContainer = AppColors.CardRaised,
    onTertiaryContainer = AppColors.Text,
    background = AppColors.Background,
    onBackground = AppColors.Text,
    surface = AppColors.Background,
    onSurface = AppColors.Text,
    surfaceVariant = AppColors.Card,
    onSurfaceVariant = AppColors.Muted,
    surfaceTint = AppColors.Card,
    inverseSurface = AppColors.Text,
    inverseOnSurface = AppColors.Background,
    surfaceBright = AppColors.CardRaised,
    surfaceDim = AppColors.Background,
    surfaceContainerLowest = AppColors.Background,
    surfaceContainerLow = AppColors.Card,
    surfaceContainer = AppColors.Card,
    surfaceContainerHigh = AppColors.CardSelected,
    surfaceContainerHighest = AppColors.CardRaised,
    outline = AppColors.Outline,
    outlineVariant = AppColors.Border,
    error = AppColors.Error,
    onError = AppColors.OnGold,
    errorContainer = androidx.compose.ui.graphics.Color(0xFF5C1F1A),
    onErrorContainer = androidx.compose.ui.graphics.Color(0xFFFFDAD5),
)

@Composable
fun DndApplicationTheme(content: @Composable () -> Unit) {
    val systemUiController = rememberSystemUiController()
    SideEffect {
        systemUiController.isSystemBarsVisible = false  // Hides both status & nav bars
    }

    MaterialTheme(
        colorScheme = AppColorScheme,
        typography = Typography,
        content = content
    )
}
