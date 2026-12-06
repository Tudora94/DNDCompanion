package com.tudorEnterprises.bagofholding.ui.theme

import androidx.compose.ui.graphics.Color

/*
 * The app's palette, from the Foundations board of the TTRPG Companion UI Workshop canvas (#176): candlelit plum,
 * gilded edges, steel blue for allies and information. Screens get most of these through MaterialTheme.colorScheme
 * (see Theme.kt); use AppColors directly for what the colour scheme has no slot for, like the selected card, the
 * information, live and danger colours, or HP.
 */
object AppColors {
    // Plum surfaces
    val Background = Color(0xFF1E1220)   // "Night Plum"
    val Card = Color(0xFF2A1A2E)         // "Velvet"
    val CardSelected = Color(0xFF3A2640)
    val CardRaised = Color(0xFF3A2640)
    val Field = Color(0xFF160C18)        // text fields and segmented controls
    val Border = Color(0xFF4A3350)
    val Outline = Color(0xFF6B5070)      // field outlines, drag handles

    // Gold
    val Gold = Color(0xFFD9A84E)         // "Gilt": filled buttons, titles, selected borders
    val GoldLight = Color(0xFFF2CF85)    // gold text and outlines on plum
    val GoldDim = Color(0xFF4A3A1C)
    val OnGold = Color(0xFF1E1220)

    // Text ("Parchment")
    val Text = Color(0xFFEFE3C8)
    val Muted = Color(0xFFB9A6BC)
    val Dim = Color(0xFF8E7A92)
    val Body = Color(0xFFE2D5BC)         // paragraphs inside cards (journal entries)

    // Steel: allies, shared things, information
    val Info = Color(0xFF16324A)
    val InfoBorder = Color(0xFF2F5F86)
    val InfoBright = Color(0xFF5BA8E0)
    val InfoText = Color(0xFFA9D6F5)

    // Live session
    val Live = Color(0xFF1F3A2A)
    val LiveBright = Color(0xFF6FCF8E)
    val LiveText = Color(0xFFCFF5DA)

    // Danger: delete buttons, harmful conditions
    val Danger = Color(0xFF5A2A24)
    val DangerText = Color(0xFFF7B38A)
    val OnDanger = Color(0xFFFFE1D2)

    val Warning = Color(0xFFF7B38A)
    val Error = Color(0xFFF7B38A)
    val Healthy = Color(0xFF6FCF8E)
    val Hurt = Color(0xFFF08A3A)          // "Candle"
    val Ember = Color(0xFFE06A4E)         // HP bars
    val Violet = Color(0xFF7B3FA0)        // "Arcane Violet"

    // Stat blocks: dark ink on parchment, and the light toast with an Undo button
    // Coins on the character sheet
    val Copper = Color(0xFFE3A27A)
    val Silver = Color(0xFFD6D6DE)

    val Parchment = Color(0xFFEFE3C8)
    val Ink = Color(0xFF2A1A2E)
    val InkRed = Color(0xFF6A1F1A)
    val InkMuted = Color(0xFF5A4A5E)
}
