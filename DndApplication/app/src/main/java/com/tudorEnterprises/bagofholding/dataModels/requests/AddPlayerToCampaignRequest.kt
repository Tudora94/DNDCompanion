package com.tudorEnterprises.bagofholding.dataModels.requests

data class AddPlayerToCampaignRequest(val userId: Int, val updateTime: Long, val characterId: Int, val roomCode: String)