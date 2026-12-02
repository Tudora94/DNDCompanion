package com.tudorEnterprises.bagofholding.dataModels

import com.tudorEnterprises.bagofholding.dataModels.requests.NewMonster

/** A fight the DM prepared ahead of a session, matching the server's PreparedEncounter. */
data class PreparedEncounter(
    val id: Int,
    val campaignId: Int,
    val name: String,
    val notes: String? = "",
    val timesRun: Int = 0,
    val monsters: List<NewMonster>? = emptyList(),
    /** Items set aside to hand out after this fight (only ones nobody holds yet). */
    val loot: List<PreparedLoot>? = emptyList()
)

data class PreparedLoot(val itemId: Int, val name: String, val itemType: Int = 0)
