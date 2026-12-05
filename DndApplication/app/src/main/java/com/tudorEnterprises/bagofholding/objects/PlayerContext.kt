package com.tudorEnterprises.bagofholding.objects

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The character a player has opened, which the player bottom nav (Sheet, Table, Journal) moves around. */
data class PlayerSeat(
    val characterId: Int,
    val characterName: String,
    val campaignId: Int?,
    val campaignName: String?,
)

enum class PlayerTab(val label: String) { Sheet("Sheet"), Table("Table"), Journal("Journal") }

/**
 * Remembers, for this run of the app, which character the player is playing. The character screen sets it and
 * the character and campaign lists clear it. Nothing is saved: after the app restarts the nav shows again once
 * the player opens a character.
 */
object PlayerContext {
    var seat: PlayerSeat? by mutableStateOf(null)
        private set

    fun open(seat: PlayerSeat) {
        this.seat = seat
    }

    fun clear() {
        seat = null
    }
}

/**
 * The tabs to show on a screen, or none. The nav only makes sense once the character is in a campaign (Table and
 * Journal belong to the campaign), and only on screens about that same character or campaign.
 */
fun playerTabsFor(seat: PlayerSeat?, characterId: Int? = null, campaignId: Int? = null): List<PlayerTab> {
    if (seat?.campaignId == null) return emptyList()
    if (characterId != null && characterId != seat.characterId) return emptyList()
    if (campaignId != null && campaignId != seat.campaignId) return emptyList()
    if (characterId == null && campaignId == null) return emptyList()
    return PlayerTab.entries
}
