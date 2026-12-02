package com.tudorEnterprises.bagofholding.networking

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.tudorEnterprises.bagofholding.dataModels.PreparedEncounter
import com.tudorEnterprises.bagofholding.dataModels.requests.NewMonster
import com.tudorEnterprises.bagofholding.dataModels.requests.SavePreparedEncounterRequest
import com.tudorEnterprises.bagofholding.dataModels.responses.PrepActionResponse
import com.tudorEnterprises.bagofholding.objects.RetroFitHttpPrepClient
import com.tudorEnterprises.bagofholding.objects.SecureStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Response

/** Prepared encounters (DM only). Actions return null on success, otherwise a message. */
class PrepHttp(val context: Context) {
    private val service = RetroFitHttpPrepClient.create(context)
    private val userId get() = SecureStorage.getUserId(context).toInt()

    /** The campaign's prepared encounters, or null if they couldn't be fetched. */
    suspend fun getEncounters(campaignId: Int): List<PreparedEncounter>? = try {
        val response = withContext(Dispatchers.IO) { service.getPreparedEncounters(userId, campaignId) }
        if (response.isSuccessful && response.body()?.success == true) response.body()?.encounters.orEmpty() else null
    } catch (ex: Exception) {
        Log.d(this::class.java.simpleName, "getEncounters failed: $ex")
        null
    }

    suspend fun save(campaignId: Int, id: Int, name: String, notes: String, monsters: List<NewMonster>, lootItemIds: List<Int>): String? =
        send { service.savePreparedEncounter(SavePreparedEncounterRequest(userId, campaignId, id, name, notes, monsters, lootItemIds)) }

    suspend fun delete(id: Int): String? = send { service.deletePreparedEncounter(userId, id) }

    private suspend fun send(call: suspend () -> Response<PrepActionResponse>): String? = try {
        val response = withContext(Dispatchers.IO) { call() }
        if (response.isSuccessful && response.body()?.success == true) null
        else (try { Gson().fromJson(response.errorBody()?.string(), PrepActionResponse::class.java)?.message } catch (ex: Exception) { null })
            ?.takeIf { it.isNotBlank() } ?: response.body()?.message ?: "That didn't work"
    } catch (ex: Exception) {
        Log.d(this::class.java.simpleName, "prep request failed: $ex")
        "Couldn't reach the server"
    }
}
