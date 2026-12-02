package com.tudorEnterprises.dndapp.dataModels.requests

data class StartSessionRequest(val userId: Int, val campaignId: Int, val characterIds: List<Int>)
data class AdjustHpRequest(val userId: Int, val sessionId: Int, val characterId: Int, val delta: Int)
data class SetConditionRequest(val userId: Int, val sessionId: Int, val characterId: Int, val condition: String, val on: Boolean)
data class GiveItemRequest(val userId: Int, val sessionId: Int, val itemId: Int, val characterId: Int)
data class GiveItemToAllRequest(val userId: Int, val sessionId: Int, val itemId: Int)
data class SimpleSessionRequest(val userId: Int, val sessionId: Int)
data class MarkNoticesSeenRequest(val userId: Int, val sessionId: Int, val noticeIds: List<Int>)
