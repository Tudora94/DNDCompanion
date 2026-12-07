package com.tudorEnterprises.bagofholding.dataModels.requests

data class SavePreparedEncounterRequest(
    val userId: Int,
    /** Null to keep it in GM tools. */
    val campaignId: Int?,
    /** 0 to create a new one. */
    val id: Int,
    val name: String,
    val notes: String,
    val monsters: List<NewMonster>,
    val lootItemIds: List<Int>,
    val lootGold: Int,
)

data class CopyEncounterToCampaignRequest(val userId: Int, val id: Int, val campaignId: Int)

data class GiveItemToCampaignRequest(val userId: Int, val campaignId: Int, val itemId: Int)
