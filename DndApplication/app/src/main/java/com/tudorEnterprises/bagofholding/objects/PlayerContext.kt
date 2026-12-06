package com.tudorEnterprises.bagofholding.objects

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The character a player has opened, which the player bottom nav moves around. */
data class PlayerSeat(
    val characterId: Int,
    val characterName: String,
    val campaignId: Int?,
    val campaignName: String?,
)

enum class PlayerTab(val label: String) { Table("Table"), Sheet("Sheet"), Dice("Dice"), Combat("Combat"), Journal("Journal") }

/** What the player's campaign has going on right now, as last seen by a screen that asked the server. */
data class TableStatus(val sessionLive: Boolean = false, val fighting: Boolean = false)

/**
 * Remembers, for this run of the app, which character the player is playing. The character screen sets it and
 * the character and campaign lists clear it. Nothing is saved: after the app restarts the nav shows again once
 * the player opens a character.
 */
object PlayerContext {
    var seat: PlayerSeat? by mutableStateOf(null)
        private set

    /** Whether the GM has a session running (and a fight on) in the seat's campaign. */
    var table: TableStatus by mutableStateOf(TableStatus())
        private set

    fun open(seat: PlayerSeat) {
        if (seat.campaignId != this.seat?.campaignId) table = TableStatus()
        this.seat = seat
    }

    fun clear() {
        seat = null
        table = TableStatus()
    }

    fun tableSeen(status: TableStatus) {
        table = status
    }
}

/**
 * The tabs to show on a screen, or none. The nav only makes sense once the character is in a campaign (the table,
 * combat and the journal belong to the campaign), and only on screens about that same character or campaign.
 * As the design canvas has it: Sheet, Dice, Combat and Journal, or Table, Sheet, Dice and Combat while the GM
 * has a session running.
 */
fun playerTabsFor(seat: PlayerSeat?, characterId: Int? = null, campaignId: Int? = null, sessionLive: Boolean = false): List<PlayerTab> {
    if (seat?.campaignId == null) return emptyList()
    if (characterId != null && characterId != seat.characterId) return emptyList()
    if (campaignId != null && campaignId != seat.campaignId) return emptyList()
    if (characterId == null && campaignId == null) return emptyList()
    return if (sessionLive) listOf(PlayerTab.Table, PlayerTab.Sheet, PlayerTab.Dice, PlayerTab.Combat)
    else listOf(PlayerTab.Sheet, PlayerTab.Dice, PlayerTab.Combat, PlayerTab.Journal)
}
