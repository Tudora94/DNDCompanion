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
