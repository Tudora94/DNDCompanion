package com.tudorEnterprises.bagofholding.networking

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.tudorEnterprises.bagofholding.dataModels.JournalEntry
import com.tudorEnterprises.bagofholding.dataModels.requests.CreateJournalEntryRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.UpdateJournalEntryRequest
import com.tudorEnterprises.bagofholding.dataModels.responses.JournalEntryResponse
import com.tudorEnterprises.bagofholding.objects.RetroFitHttpJournalClient
import com.tudorEnterprises.bagofholding.objects.SecureStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Response

class JournalHttp(val context: Context) {
    private val journalService = RetroFitHttpJournalClient.create(context)
    private val userId get() = SecureStorage.getUserId(context).toInt()

    /** The entries this user can see, or null if they couldn't be fetched. */
    suspend fun getJournal(campaignId: Int): List<JournalEntry>? {
        return try {
            val response = withContext(Dispatchers.IO) { journalService.getJournal(userId, campaignId) }
            if (response.isSuccessful && response.body()?.success == true) response.body()?.entries ?: emptyList() else null
        } catch (ex: Exception) {
            Log.d(this::class.java.simpleName, "getJournal failed with exception: $ex")
            null
        }
    }

    /** Each of these returns null on success, otherwise a message saying why it failed. */
    suspend fun createEntry(campaignId: Int, title: String, body: String, sessionDate: String, isShared: Boolean, updateTime: Long, sessionId: Int? = null): String? =
        send { journalService.createEntry(CreateJournalEntryRequest(userId, updateTime, campaignId, title, body, sessionDate, isShared, sessionId)) }

    suspend fun updateEntry(entryId: Int, title: String, body: String, sessionDate: String, isShared: Boolean, updateTime: Long): String? =
        send { journalService.updateEntry(UpdateJournalEntryRequest(userId, updateTime, entryId, title, body, sessionDate, isShared)) }

    suspend fun deleteEntry(entryId: Int): String? = send { journalService.deleteEntry(userId, entryId) }

    private suspend fun send(call: suspend () -> Response<JournalEntryResponse>): String? {
        return try {
            val response = withContext(Dispatchers.IO) { call() }
            if (response.isSuccessful && response.body()?.success == true) {
                null
            } else {
                val errorMessage = try {
                    Gson().fromJson(response.errorBody()?.string(), JournalEntryResponse::class.java)?.message
                } catch (ex: Exception) {
                    null
                }
                errorMessage?.takeIf { it.isNotBlank() } ?: response.body()?.message ?: "Couldn't save the journal entry"
            }
        } catch (ex: Exception) {
            Log.d(this::class.java.simpleName, "journal request failed with exception: $ex")
            "Couldn't reach the server"
        }
    }
}
