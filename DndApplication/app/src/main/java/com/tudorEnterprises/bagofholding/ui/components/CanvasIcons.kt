package com.tudorEnterprises.bagofholding.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Line icons drawn as the design canvas draws them (24-unit grid, round 1.8-2 strokes), for the places where the
 * Material set has nothing close: the GM's session bar and table actions, and the player's bottom bar. Tint them like any icon.
 */
object CanvasIcons {
    /** A circle as path data, since vector paths have no circle element. */
    private fun circle(cx: Float, cy: Float, r: Float) = "M${cx - r},$cy a$r,$r 0 1,0 ${2 * r},0 a$r,$r 0 1,0 ${-2 * r},0"

    private fun icon(name: String, stroke: Float, vararg paths: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach { d ->
                addPath(
                    pathData = addPathNodes(d),
                    fill = null,
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = stroke,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    /** The table: one big circle with four seats around it. */
    val Table = icon("Table", 1.8f, circle(12f, 12f, 5f), circle(12f, 3.5f, 1.5f), circle(20.5f, 12f, 1.5f), circle(12f, 20.5f, 1.5f), circle(3.5f, 12f, 1.5f))

    /** A sword, for combat. */
    val Sword = icon("Sword", 1.8f, "M14.5 3.5 20 9l-9 9-3-3 9-9 M4 20l4-4")

    /** A chest, for loot. */
    val Chest = icon("Chest", 1.8f, "M4 10h16v10H4z M4 10l2-5h12l2 5 M10 14h4")

    /** Sliders, for GM tools. */
    val Sliders = icon("Sliders", 1.8f, "M4 6h9M17 6h3M4 12h3M11 12h9M4 18h11M19 18h1", circle(15f, 6f, 2f), circle(9f, 12f, 2f), circle(17f, 18f, 2f))

    /** A bulleted list, for the session log. */
    val Log = icon("Log", 2f, "M8 6h12 M8 12h12 M8 18h12 M4 6h.01 M4 12h.01 M4 18h.01")

    /** A crescent moon, for a long rest. */
    val Moon = icon("Moon", 2f, "M20 14.5A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.5z")

    /** Two people, for NPCs. */
    val People = icon("People", 2f, circle(9f, 8f, 3.5f), "M3 20c0-3.5 2.7-6 6-6s6 2.5 6 6 M16 4.5a3.5 3.5 0 0 1 0 7 M18 14c2 .8 3 2.8 3 6")

    /** A plus, for adding to the fight. */
    val Plus = icon("Plus", 2f, "M12 5v14 M5 12h14")

    // The player's bottom bar.

    /** A page with lines, for the character sheet. */
    val Sheet = icon("Sheet", 1.8f, "M5 3h11l3 3v15H5z M9 8h6 M9 12h6 M9 16h4")

    /** A d20, for the dice tray. */
    val Dice = icon("Dice", 1.8f, "M12 2 21 7v10l-9 5-9-5V7z M12 2 7.5 14h9z")

    /** An open book, for the journal. */
    val Journal = icon("Journal", 1.8f, "M4 5c3-1 5-1 8 1v14c-3-2-5-2-8-1z M20 5c-3-1-5-1-8 1v14c3-2 5-2 8-1z")

    /** A table seen from the side, for the player's live session. */
    val TableTop = icon("TableTop", 1.8f, "M4 10h16v4H4z M6 14v6 M18 14v6")

    /** Back: a thin chevron pointing left, in every header. */
    val Back = icon("Back", 2f, "M15 5l-7 7 7 7")

    /** Copy: two overlapping squares. */
    val Copy = icon("Copy", 1.8f, "M8 8h12v12H8z M16 8V4H4v12h4")

    /** Send or share: an arrow up out of a tray. */
    val Upload = icon("Upload", 1.8f, "M12 3v12 M7 8l5-5 5 5 M5 14v6h14v-6")

    /** A tick, for something done. */
    val Check = icon("Check", 2.2f, "m5 12 5 5 9-10")

    /** A chevron pointing right, at the end of a row that opens something. */
    /** An arrow up, for "Level 8 is ready". */
    val Up = icon("Up", 2f, "M12 19V5 M6 11l6-6 6 6")

    val Chevron = icon("Chevron", 2f, "M9 5l7 7-7 7")

    /** Settings: a gear outline. */
    val Gear = icon(
        "Gear", 1.8f, circle(12f, 12f, 3f),
        "M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z",
    )

    /** Inventory: a bag with a handle. */
    val Bag = icon("Bag", 1.8f, "M4 8h16v12H4z M8 8V5h8v3 M4 13h16")
}
