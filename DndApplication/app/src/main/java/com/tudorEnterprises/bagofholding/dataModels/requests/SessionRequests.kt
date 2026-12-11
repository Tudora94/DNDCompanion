package com.tudorEnterprises.bagofholding.dataModels.requests

data class StartSessionRequest(val userId: Int, val campaignId: Int, val characterIds: List<Int>)
data class AdjustHpRequest(val userId: Int, val sessionId: Int, val characterId: Int, val delta: Int)
data class SetConditionRequest(val userId: Int, val sessionId: Int, val characterId: Int, val condition: String, val on: Boolean, val rounds: Int = 0)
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
data class SetMonsterConditionRequest(val userId: Int, val sessionId: Int, val combatantId: Int, val condition: String, val on: Boolean, val rounds: Int = 0)
data class BeginCombatRequest(val userId: Int, val sessionId: Int, val rollHp: Boolean)
data class CombatantRequest(val userId: Int, val sessionId: Int, val combatantId: Int)
data class SetFateRequest(val userId: Int, val sessionId: Int, val combatantId: Int, val fate: Int)
data class UndoRequest(val userId: Int, val sessionId: Int, val eventId: Int)
/** [action]: 1 introduce, 2 reveal their real name, 3 reveal the section [sectionId]. */
data class NpcActionRequest(val userId: Int, val sessionId: Int, val npcId: Int, val action: Int, val sectionId: Int? = null)
/** [characterId] null = everyone at the table. [kind]: 1 ability check, 2 saving throw. */
data class RequestRollRequest(val userId: Int, val sessionId: Int, val characterId: Int?, val kind: Int, val ability: String, val dc: Int)
data class SendRollRequest(val userId: Int, val sessionId: Int, val requestId: Int, val characterId: Int, val total: Int)
/** Hit Dice spent during the GM's short rest: [rolled] is the dice's total, before the Constitution modifier. */
data class SpendHitDiceRequest(val userId: Int, val sessionId: Int, val characterId: Int, val dice: Int, val rolled: Int)
data class DeathSaveRequest(val userId: Int, val sessionId: Int, val characterId: Int, val roll: Int)
data class UseItemRequest(val userId: Int, val sessionId: Int, val characterId: Int, val itemId: Int, val amount: Int)
/** [fromEncounterId]: the finished fight whose prepared gold this is, which clears it from the Loot tab. */
data class GiveCoinsRequest(val userId: Int, val sessionId: Int, val gold: Int, val characterIds: List<Int>, val toPartyFund: Boolean, val fromEncounterId: Int? = null)
data class SkipEncounterGoldRequest(val userId: Int, val sessionId: Int, val encounterId: Int)
