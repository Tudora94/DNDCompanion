package com.tudorEnterprises.bagofholding.dataModels.responses

/** [undoEventId] and [undoText] are for the GM's Undo toast; null when there's nothing to undo. */
data class SessionActionResponse(
    val success: Boolean,
    val message: String?,
    val sessionId: Int,
    val undoEventId: Int? = null,
    val undoText: String? = null,
)

data class EndSessionResponse(
    val success: Boolean,
    val message: String?,
    val sessionId: Int,
    val recapTitle: String?,
    val recapBody: String?,
    val startedTime: Long = 0,
    val endedTime: Long = 0,
    val fights: List<RecapFight>? = emptyList(),
    /** Items and coins handed out, as log lines. */
    val loot: List<String>? = emptyList(),
)

/** A fight in the recap, e.g. "Fight 1", 3 rounds, "2 of 3 monsters defeated". */
data class RecapFight(val name: String = "", val rounds: Int = 0, val summary: String = "")

/** A past session on the GM's campaign page. [title] is the GM's saved recap title, "" if there's none. */
data class SessionSummary(
    val id: Int = 0,
    val sessionNumber: Int = 0,
    val startedTime: Long = 0,
    val endedTime: Long = 0,
    val title: String? = "",
    val combats: Int = 0,
    val lootGold: Int = 0,
)

data class SessionHistoryResponse(
    val success: Boolean = false,
    val message: String? = "",
    val nextSessionNumber: Int = 1,
    val liveSessionNumber: Int? = null,
    val sessions: List<SessionSummary>? = emptyList(),
)

/** A past session's recap page, for the GM: their saved recap, fights, loot and private notes. */
data class SessionRecapResponse(
    val success: Boolean = false,
    val message: String? = "",
    val sessionId: Int = 0,
    val sessionNumber: Int = 0,
    val campaignId: Int = 0,
    val campaignName: String? = "",
    val isLive: Boolean = false,
    val startedTime: Long = 0,
    val endedTime: Long = 0,
    val recapEntryId: Int? = null,
    val recapTitle: String? = "",
    val recapBody: String? = "",
    val recapShared: Boolean = false,
    /** yyyy-MM-dd */
    val recapDate: String? = "",
    val notesEntryId: Int? = null,
    val notes: String? = "",
    /** Gold handed out during the session. */
    val lootGold: Int = 0,
    val fights: List<RecapFight>? = emptyList(),
    val loot: List<String>? = emptyList(),
)
