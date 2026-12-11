package com.tudorEnterprises.bagofholding.networking

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.tudorEnterprises.bagofholding.dataModels.LiveSessionState
import com.tudorEnterprises.bagofholding.dataModels.requests.AddMonstersRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.AdjustHpRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.AdjustMonsterHpRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.BeginCombatRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.CombatantRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.DeathSaveRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.GiveCoinsRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.NpcActionRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.RequestRollRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.SendRollRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.SetFateRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.UndoRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.UseItemRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.NewMonster
import com.tudorEnterprises.bagofholding.dataModels.requests.SetInitiativeRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.SetMonsterConditionRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.StartEncounterRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.GiveItemRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.GiveItemToAllRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.MarkNoticesSeenRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.SetConditionRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.SimpleSessionRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.StartSessionRequest
import com.tudorEnterprises.bagofholding.dataModels.responses.EndSessionResponse
import com.tudorEnterprises.bagofholding.dataModels.responses.SessionActionResponse
import com.tudorEnterprises.bagofholding.objects.RetroFitHttpSessionClient
import com.tudorEnterprises.bagofholding.objects.SecureStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Response

/** What a live session action came back with: [error] to show, or null on success, and the GM's Undo offer if any. */
data class SessionResult(val error: String? = null, val undoEventId: Int? = null, val undoText: String? = null)

/** Live session calls. Actions return a [SessionResult]. */
class SessionHttp(val context: Context) {
    private val service = RetroFitHttpSessionClient.create(context)
    private val userId get() = SecureStorage.getUserId(context).toInt()

    /** The campaign's live state, or null if the server couldn't be reached. */
    suspend fun getLiveSession(campaignId: Int): LiveSessionState? = try {
        val response = withContext(Dispatchers.IO) { service.getLiveSession(userId, campaignId) }
        if (response.isSuccessful) response.body() else null
    } catch (ex: Exception) {
        Log.d(this::class.java.simpleName, "getLiveSession failed: $ex")
        null
    }

    /** The campaign's ended sessions and the next session's number, for the GM; null when offline or refused. */
    suspend fun getSessionHistory(campaignId: Int): com.tudorEnterprises.bagofholding.dataModels.responses.SessionHistoryResponse? = try {
        val response = withContext(Dispatchers.IO) { service.getSessionHistory(userId, campaignId) }
        response.body()?.takeIf { response.isSuccessful && it.success }
    } catch (ex: Exception) {
        Log.d(this::class.java.simpleName, "getSessionHistory failed: $ex")
        null
    }

    /** One past session's recap, for the GM; null when offline or refused. */
    suspend fun getSessionRecap(sessionId: Int): com.tudorEnterprises.bagofholding.dataModels.responses.SessionRecapResponse? = try {
        val response = withContext(Dispatchers.IO) { service.getSessionRecap(userId, sessionId) }
        response.body()?.takeIf { response.isSuccessful && it.success }
    } catch (ex: Exception) {
        Log.d(this::class.java.simpleName, "getSessionRecap failed: $ex")
        null
    }

    /** Returns the new session's id, or a message saying why it couldn't start. */
    suspend fun startSession(campaignId: Int, characterIds: List<Int>): Pair<Int?, String?> = try {
        val response = withContext(Dispatchers.IO) { service.startSession(StartSessionRequest(userId, campaignId, characterIds)) }
        val body = response.body()
        if (response.isSuccessful && body?.success == true) Pair(body.sessionId, null) else Pair(null, errorMessage(response, "Couldn't start the session"))
    } catch (ex: Exception) {
        Pair(null, "Couldn't reach the server")
    }

    suspend fun adjustHp(sessionId: Int, characterId: Int, delta: Int) = send { service.adjustHp(AdjustHpRequest(userId, sessionId, characterId, delta)) }
    suspend fun setCondition(sessionId: Int, characterId: Int, condition: String, on: Boolean, rounds: Int = 0) =
        send { service.setCondition(SetConditionRequest(userId, sessionId, characterId, condition, on, rounds)) }
    suspend fun giveItem(sessionId: Int, itemId: Int, characterId: Int) = send { service.giveItem(GiveItemRequest(userId, sessionId, itemId, characterId)) }
    suspend fun giveItemToAll(sessionId: Int, itemId: Int) = send { service.giveItemToAll(GiveItemToAllRequest(userId, sessionId, itemId)) }
    suspend fun longRest(sessionId: Int) = send { service.longRest(SimpleSessionRequest(userId, sessionId)) }
    suspend fun shortRest(sessionId: Int) = send { service.shortRest(SimpleSessionRequest(userId, sessionId)) }
    suspend fun endShortRest(sessionId: Int) = send { service.endShortRest(SimpleSessionRequest(userId, sessionId)) }
    suspend fun spendHitDice(sessionId: Int, characterId: Int, dice: Int, rolled: Int) =
        send { service.spendHitDice(com.tudorEnterprises.bagofholding.dataModels.requests.SpendHitDiceRequest(userId, sessionId, characterId, dice, rolled)) }
    suspend fun markNoticesSeen(sessionId: Int, ids: List<Int>) = send { service.markNoticesSeen(MarkNoticesSeenRequest(userId, sessionId, ids)) }
    suspend fun undo(sessionId: Int, eventId: Int) = send { service.undo(UndoRequest(userId, sessionId, eventId)) }

    // ----- NPCs, rolls, items and coins -----
    suspend fun npcAction(sessionId: Int, npcId: Int, action: Int, sectionId: Int? = null) =
        send { service.npcAction(NpcActionRequest(userId, sessionId, npcId, action, sectionId)) }
    suspend fun requestRoll(sessionId: Int, characterId: Int?, kind: Int, ability: String, dc: Int) =
        send { service.requestRoll(RequestRollRequest(userId, sessionId, characterId, kind, ability, dc)) }
    suspend fun sendRoll(sessionId: Int, requestId: Int, characterId: Int, total: Int) =
        send { service.sendRoll(SendRollRequest(userId, sessionId, requestId, characterId, total)) }
    suspend fun closeRoll(sessionId: Int) = send { service.closeRoll(SimpleSessionRequest(userId, sessionId)) }
    suspend fun deathSave(sessionId: Int, characterId: Int, roll: Int) = send { service.deathSave(DeathSaveRequest(userId, sessionId, characterId, roll)) }
    suspend fun useItem(sessionId: Int, characterId: Int, itemId: Int, amount: Int) =
        send { service.useItem(UseItemRequest(userId, sessionId, characterId, itemId, amount)) }
    suspend fun giveCoins(sessionId: Int, gold: Int, characterIds: List<Int>, toPartyFund: Boolean, fromEncounterId: Int? = null) =
        send { service.giveCoins(GiveCoinsRequest(userId, sessionId, gold, characterIds, toPartyFund, fromEncounterId)) }
    suspend fun skipEncounterGold(sessionId: Int, encounterId: Int) =
        send { service.skipEncounterGold(com.tudorEnterprises.bagofholding.dataModels.requests.SkipEncounterGoldRequest(userId, sessionId, encounterId)) }

    // ----- combat -----
    suspend fun startEncounter(sessionId: Int, monsters: List<NewMonster>, preparedEncounterId: Int? = null) =
        send { service.startEncounter(StartEncounterRequest(userId, sessionId, monsters, preparedEncounterId)) }
    suspend fun addMonsters(sessionId: Int, monsters: List<NewMonster>) = send { service.addMonsters(AddMonstersRequest(userId, sessionId, monsters)) }
    suspend fun setInitiative(sessionId: Int, combatantId: Int, initiative: Int) = send { service.setInitiative(SetInitiativeRequest(userId, sessionId, combatantId, initiative)) }
    suspend fun rollForMonsters(sessionId: Int) = send { service.rollForMonsters(SimpleSessionRequest(userId, sessionId)) }
    suspend fun beginCombat(sessionId: Int, rollHp: Boolean) = send { service.beginCombat(BeginCombatRequest(userId, sessionId, rollHp)) }
    suspend fun nextTurn(sessionId: Int) = send { service.nextTurn(SimpleSessionRequest(userId, sessionId)) }
    suspend fun previousTurn(sessionId: Int) = send { service.previousTurn(SimpleSessionRequest(userId, sessionId)) }
    suspend fun adjustMonsterHp(sessionId: Int, combatantId: Int, delta: Int) = send { service.adjustMonsterHp(AdjustMonsterHpRequest(userId, sessionId, combatantId, delta)) }
    suspend fun setMonsterCondition(sessionId: Int, combatantId: Int, condition: String, on: Boolean, rounds: Int = 0) =
        send { service.setMonsterCondition(SetMonsterConditionRequest(userId, sessionId, combatantId, condition, on, rounds)) }
    suspend fun removeCombatant(sessionId: Int, combatantId: Int) = send { service.removeCombatant(CombatantRequest(userId, sessionId, combatantId)) }
    suspend fun revealCombatantName(sessionId: Int, combatantId: Int) = send { service.revealCombatantName(CombatantRequest(userId, sessionId, combatantId)) }
    suspend fun setFate(sessionId: Int, combatantId: Int, fate: Int) = send { service.setFate(SetFateRequest(userId, sessionId, combatantId, fate)) }
    suspend fun endCombat(sessionId: Int) = send { service.endCombat(SimpleSessionRequest(userId, sessionId)) }

    /** Ends the session; on success returns the recap draft. */
    suspend fun endSession(sessionId: Int): Pair<EndSessionResponse?, String?> = try {
        val response = withContext(Dispatchers.IO) { service.endSession(SimpleSessionRequest(userId, sessionId)) }
        val body = response.body()
        if (response.isSuccessful && body?.success == true) Pair(body, null) else Pair(null, errorMessage(response, "Couldn't end the session"))
    } catch (ex: Exception) {
        Pair(null, "Couldn't reach the server")
    }

    private suspend fun send(call: suspend () -> Response<SessionActionResponse>): SessionResult = try {
        val response = withContext(Dispatchers.IO) { call() }
        val body = response.body()
        if (response.isSuccessful && body?.success == true) SessionResult(null, body.undoEventId, body.undoText)
        else SessionResult(errorMessage(response, "That didn't work"))
    } catch (ex: Exception) {
        Log.d(this::class.java.simpleName, "session request failed: $ex")
        SessionResult("Couldn't reach the server")
    }

    private fun <T> errorMessage(response: Response<T>, fallback: String): String {
        val fromError = try {
            Gson().fromJson(response.errorBody()?.string(), SessionActionResponse::class.java)?.message
        } catch (ex: Exception) {
            null
        }
        val fromBody = (response.body() as? SessionActionResponse)?.message ?: (response.body() as? EndSessionResponse)?.message
        return fromError?.takeIf { it.isNotBlank() } ?: fromBody?.takeIf { it.isNotBlank() } ?: fallback
    }
}
