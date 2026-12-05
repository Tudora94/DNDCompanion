package com.tudorEnterprises.bagofholding.dataModels.requests

data class StartSessionRequest(val userId: Int, val campaignId: Int, val characterIds: List<Int>)
data class AdjustHpRequest(val userId: Int, val sessionId: Int, val characterId: Int, val delta: Int)
data class SetConditionRequest(val userId: Int, val sessionId: Int, val characterId: Int, val condition: String, val on: Boolean)
data class GiveItemRequest(val userId: Int, val sessionId: Int, val itemId: Int, val characterId: Int)
data class GiveItemToAllRequest(val userId: Int, val sessionId: Int, val itemId: Int)
data class SimpleSessionRequest(val userId: Int, val sessionId: Int)
data class MarkNoticesSeenRequest(val userId: Int, val sessionId: Int, val noticeIds: List<Int>)

data class NewMonster(
    val name: String,
    val hp: Int,
    val armorClass: Int,
    val initiativeBonus: Int,
    val count: Int,
    /** Shown to players instead of the name until the GM reveals it. */
    val shownName: String? = null,
    /** From the GM's monster library; the server uses its current stats. */
    val monsterId: Int? = null,
    /** One of the campaign's NPCs; they come in once, on their current HP. */
    val npcId: Int? = null,
)
data class StartEncounterRequest(val userId: Int, val sessionId: Int, val monsters: List<NewMonster>, val preparedEncounterId: Int? = null)
data class AddMonstersRequest(val userId: Int, val sessionId: Int, val monsters: List<NewMonster>)
data class SetInitiativeRequest(val userId: Int, val sessionId: Int, val combatantId: Int, val initiative: Int)
data class AdjustMonsterHpRequest(val userId: Int, val sessionId: Int, val combatantId: Int, val delta: Int)
data class SetMonsterConditionRequest(val userId: Int, val sessionId: Int, val combatantId: Int, val condition: String, val on: Boolean)
