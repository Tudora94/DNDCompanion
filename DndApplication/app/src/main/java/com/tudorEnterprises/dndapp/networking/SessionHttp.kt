package com.tudorEnterprises.dndapp.networking

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.tudorEnterprises.dndapp.dataModels.LiveSessionState
import com.tudorEnterprises.dndapp.dataModels.requests.AdjustHpRequest
import com.tudorEnterprises.dndapp.dataModels.requests.GiveItemRequest
import com.tudorEnterprises.dndapp.dataModels.requests.GiveItemToAllRequest
import com.tudorEnterprises.dndapp.dataModels.requests.MarkNoticesSeenRequest
import com.tudorEnterprises.dndapp.dataModels.requests.SetConditionRequest
import com.tudorEnterprises.dndapp.dataModels.requests.SimpleSessionRequest
import com.tudorEnterprises.dndapp.dataModels.requests.StartSessionRequest
import com.tudorEnterprises.dndapp.dataModels.responses.EndSessionResponse
import com.tudorEnterprises.dndapp.dataModels.responses.SessionActionResponse
import com.tudorEnterprises.dndapp.objects.RetroFitHttpSessionClient
import com.tudorEnterprises.dndapp.objects.SecureStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Response

/** Live session calls. Actions return null on success, otherwise a message to show. */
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

    /** Returns the new session's id, or a message saying why it couldn't start. */
    suspend fun startSession(campaignId: Int, characterIds: List<Int>): Pair<Int?, String?> = try {
        val response = withContext(Dispatchers.IO) { service.startSession(StartSessionRequest(userId, campaignId, characterIds)) }
        val body = response.body()
        if (response.isSuccessful && body?.success == true) Pair(body.sessionId, null) else Pair(null, errorMessage(response, "Couldn't start the session"))
    } catch (ex: Exception) {
        Pair(null, "Couldn't reach the server")
    }

    suspend fun adjustHp(sessionId: Int, characterId: Int, delta: Int) = send { service.adjustHp(AdjustHpRequest(userId, sessionId, characterId, delta)) }
    suspend fun setCondition(sessionId: Int, characterId: Int, condition: String, on: Boolean) = send { service.setCondition(SetConditionRequest(userId, sessionId, characterId, condition, on)) }
    suspend fun giveItem(sessionId: Int, itemId: Int, characterId: Int) = send { service.giveItem(GiveItemRequest(userId, sessionId, itemId, characterId)) }
    suspend fun giveItemToAll(sessionId: Int, itemId: Int) = send { service.giveItemToAll(GiveItemToAllRequest(userId, sessionId, itemId)) }
    suspend fun longRest(sessionId: Int) = send { service.longRest(SimpleSessionRequest(userId, sessionId)) }
    suspend fun markNoticesSeen(sessionId: Int, ids: List<Int>) = send { service.markNoticesSeen(MarkNoticesSeenRequest(userId, sessionId, ids)) }

    /** Ends the session; on success returns the recap draft. */
    suspend fun endSession(sessionId: Int): Pair<EndSessionResponse?, String?> = try {
        val response = withContext(Dispatchers.IO) { service.endSession(SimpleSessionRequest(userId, sessionId)) }
        val body = response.body()
        if (response.isSuccessful && body?.success == true) Pair(body, null) else Pair(null, errorMessage(response, "Couldn't end the session"))
    } catch (ex: Exception) {
        Pair(null, "Couldn't reach the server")
    }

    private suspend fun send(call: suspend () -> Response<SessionActionResponse>): String? = try {
        val response = withContext(Dispatchers.IO) { call() }
        if (response.isSuccessful && response.body()?.success == true) null else errorMessage(response, "That didn't work")
    } catch (ex: Exception) {
        Log.d(this::class.java.simpleName, "session request failed: $ex")
        "Couldn't reach the server"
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
