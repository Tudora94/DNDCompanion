package com.tudorEnterprises.bagofholding.dataModels

import com.tudorEnterprises.bagofholding.dataModels.requests.NewMonster

/**
 * A fight the GM prepared ahead of a session, matching the server's PreparedEncounter. [campaignId] is null for one
 * kept in GM tools, which is copied into campaigns (#222).
 */
data class PreparedEncounter(
    val id: Int,
    val campaignId: Int?,
    val name: String,
    val notes: String? = "",
    val timesRun: Int = 0,
    val monsters: List<NewMonster>? = emptyList(),
    /** Items set aside to hand out after this fight (only ones nobody holds yet). */
    val loot: List<PreparedLoot>? = emptyList(),
    /** Gold (gp) to hand out after the fight: it waits in the Loot tab once the fight ends. */
    val lootGold: Int = 0,
    /** For one kept in GM tools: the campaigns that have a copy (#238). */
    val inCampaigns: List<CampaignCopy>? = emptyList(),
)

data class PreparedLoot(val itemId: Int, val name: String, val itemType: Int = 0)
