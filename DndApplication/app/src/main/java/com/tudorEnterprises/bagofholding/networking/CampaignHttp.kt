package com.tudorEnterprises.bagofholding.networking

import com.google.gson.Gson
import com.tudorEnterprises.bagofholding.dataModels.requests.ArchiveCampaignRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.AwardLevelRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.RemovePlayerRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.RenameCampaignRequest
import com.tudorEnterprises.bagofholding.dataModels.responses.CampaignActionResponse
import android.content.Context
import android.util.Log
import com.tudorEnterprises.bagofholding.dataModels.requests.CreateCampaignRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.GetRoomCodeRequest
import com.tudorEnterprises.bagofholding.dataModels.responses.CampaignCharacterResponse
import com.tudorEnterprises.bagofholding.dataModels.responses.CreateCampaignResponse
import com.tudorEnterprises.bagofholding.objects.RetroFitHttpCampaignClient
import com.tudorEnterprises.bagofholding.objects.SecureStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Response

class CampaignHttp(val context: Context) {
    private val campaignService = RetroFitHttpCampaignClient.create(context)

    suspend fun newCampaign(campaignName: String, updateTime: Long) : Int {
        val userId = SecureStorage.getUserId(context).toInt()
        val response = withContext(Dispatchers.IO) {
            campaignService.createCampaign(CreateCampaignRequest(userId, campaignName, updateTime))
        }

        return if(response.isSuccessful) {
            Log.i("CampaignHttp", "campaignId = ${response.body()?.campaignId}")
            response.body()?.campaignId ?: 0
        } else {
            Log.i("CampaignHttp", "Create Campaign Failed = ${response.code()}")
            0
        }
    }

    suspend fun getCampaigns() : List<CreateCampaignResponse>? {
        val userId = SecureStorage.getUserId(context).toInt()

        var response : Response<List<CreateCampaignResponse>?>?
        try {

            response = withContext(Dispatchers.IO) {
                campaignService.getCampaignsForUser(userId)
            }
        } catch (ex: Exception) {
            Log.d("exception", ex.toString())
            response = null
        }

        return if(response != null) {
            if (response.isSuccessful) {
                Log.d("CampaignHttp", "${response.body()}")
                if (response.body() != null) {
                    Log.d("CampaignHttp", "getCallMade")
                }
                response.body()
            } else {
                null
            }
        } else {
            null
        }
    }

    suspend fun deleteCampaign(campaignId: Int) : Boolean {
        Log.d(this::class.java.simpleName,"campaignId sent for deletion $campaignId")
        val response = withContext(Dispatchers.IO) {
            campaignService.deleteCampaignById(SecureStorage.getUserId(context).toInt(), campaignId)
        }
        return response.body()?.success == true
    }

    /** The campaign's current invite code, "" if it has none, or null if the server couldn't be asked. */
    suspend fun getCurrentRoomCode(campaignId: Int): String? = try {
        val response = withContext(Dispatchers.IO) { campaignService.getCampaignCode(campaignId) }
        if (response.isSuccessful) response.body()?.campaignRoomCode.orEmpty() else null
    } catch (ex: Exception) {
        Log.d(this::class.java.simpleName, "getCurrentRoomCode failed: $ex")
        null
    }

    /** Makes a new invite code; the old one stops working. */
    suspend fun getRoomCode(campaignId: Int) : String? {
        val response = withContext(Dispatchers.IO) {
            campaignService.generateRoomCode(GetRoomCodeRequest(campaignId = campaignId))
        }
        if(response.isSuccessful) {
            return response.body()?.campaignRoomCode
        }
        return ""
    }

    suspend fun getCampaignCharacters(campaignId: Int) : List<CampaignCharacterResponse>?{
        val response = withContext(Dispatchers.IO) {
            campaignService.getPlayers(campaignId)
        }
        if (response.body() != null) {
            return response.body()
        }
        return null
    }

    suspend fun renameCampaign(campaignId: Int, name: String): String? =
        action { campaignService.renameCampaign(RenameCampaignRequest(campaignId, name, System.currentTimeMillis())) }

    suspend fun setArchived(campaignId: Int, archived: Boolean): String? =
        action { campaignService.archiveCampaign(ArchiveCampaignRequest(campaignId, archived, System.currentTimeMillis())) }

    suspend fun removePlayer(campaignId: Int, characterId: Int): String? =
        action { campaignService.removePlayer(RemovePlayerRequest(campaignId, characterId, System.currentTimeMillis())) }

    suspend fun awardLevel(campaignId: Int, characterIds: List<Int>): String? =
        action { campaignService.awardLevel(AwardLevelRequest(campaignId, characterIds, System.currentTimeMillis())) }

    /** Runs a campaign settings call: null if it worked, else the message to show. */
    private suspend fun action(call: suspend () -> Response<CampaignActionResponse>): String? = try {
        val response = withContext(Dispatchers.IO) { call() }
        val body = response.body() ?: response.errorBody()?.string()?.let {
            runCatching { Gson().fromJson(it, CampaignActionResponse::class.java) }.getOrNull()
        }
        if (response.isSuccessful && body?.success == true) null
        else body?.message?.takeIf { it.isNotBlank() } ?: "Something went wrong. Try again."
    } catch (ex: Exception) {
        Log.d(this::class.java.simpleName, "campaign action failed: $ex")
        "Couldn't reach the server. Check your connection and try again."
    }
}
