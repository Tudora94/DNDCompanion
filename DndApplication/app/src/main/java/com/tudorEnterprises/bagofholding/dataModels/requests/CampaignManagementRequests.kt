package com.tudorEnterprises.bagofholding.dataModels.requests

/** Bodies for the GM's campaign settings and Award a level (#184). */
data class RenameCampaignRequest(val campaignId: Int, val name: String, val updateTime: Long)

data class ArchiveCampaignRequest(val campaignId: Int, val archived: Boolean, val updateTime: Long)

data class RemovePlayerRequest(val campaignId: Int, val characterId: Int, val updateTime: Long)

data class AwardLevelRequest(val campaignId: Int, val characterIds: List<Int>, val updateTime: Long)
