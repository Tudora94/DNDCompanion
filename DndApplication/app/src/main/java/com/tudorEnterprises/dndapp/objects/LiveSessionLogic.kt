package com.tudorEnterprises.dndapp.objects

import com.tudorEnterprises.dndapp.constants.ItemType

/** Small rules used by the live session screens, kept here so they can be unit tested. */
object LiveSessionLogic {
    /** Share of max HP remaining, 0..1. A character with no max HP set shows as full. */
    fun hpFraction(current: Int, max: Int): Float = if (max <= 0) 1f else (current.toFloat() / max).coerceIn(0f, 1f)

    enum class HpBand { HEALTHY, HURT, CRITICAL }

    /** Above half: healthy; above a quarter: hurt; otherwise critical. */
    fun hpBand(current: Int, max: Int): HpBand {
        val f = hpFraction(current, max)
        return when {
            f > 0.5f -> HpBand.HEALTHY
            f > 0.25f -> HpBand.HURT
            else -> HpBand.CRITICAL
        }
    }

    /** "HP 12/20 (+3)" */
    fun hpText(current: Int, max: Int, temp: Int): String = "HP $current/$max" + if (temp > 0) " (+$temp)" else ""

    /** A typed damage/heal amount: a whole number from 1 to 9999, otherwise null. */
    fun parseAmount(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in 1..9999 }

    /** What the DM sees on a loot item, e.g. "Quest item · 1 secret section". Players never see the secret part. */
    fun lootLabel(itemType: Int, secretSections: Int): String {
        val type = ItemType.fromValue(itemType).label
        return when {
            secretSections <= 0 -> type
            secretSections == 1 -> "$type · 1 secret section"
            else -> "$type · $secretSections secret sections"
        }
    }
}
