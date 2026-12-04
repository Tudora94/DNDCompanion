package com.tudorEnterprises.bagofholding.ui.theme

import androidx.compose.ui.graphics.Color

/*
 * The app's palette (#170), from the character creation wizard's design (#162): dark plum, gold accents.
 * Screens get these through MaterialTheme.colorScheme (see Theme.kt); use AppColors directly only for things the
 * colour scheme has no slot for, like the selected card or HP colours.
 */
object AppColors {
    val Background = Color(0xFF17111C)
    val Card = Color(0xFF241A2B)
    val CardSelected = Color(0xFF2E2133)
    val CardRaised = Color(0xFF382A3E)
    val Border = Color(0xFF3B2D43)
    val Outline = Color(0xFF6E5C76)
    val Gold = Color(0xFFD9AE5B)
    val GoldDim = Color(0xFF4A3A1C)
    val OnGold = Color(0xFF1E1508)
    val Text = Color(0xFFF2E9F4)
    val Muted = Color(0xFFB09DB7)
    val Warning = Color(0xFFF0A36B)
    val Error = Color(0xFFF2867A)
    val Healthy = Color(0xFF7FC79A)
    val Hurt = Color(0xFFE59A4F)
}
