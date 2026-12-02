package com.tudorEnterprises.bagofholding.interfaces

import com.tudorEnterprises.bagofholding.dataModels.LiveSessionState
import com.tudorEnterprises.bagofholding.dataModels.requests.AddMonstersRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.AdjustHpRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.AdjustMonsterHpRequest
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
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

interface SessionService {
    @GET("api/Session/GetLiveSession/{userId}/{campaignId}")
    suspend fun getLiveSession(@Path("userId") userId: Int, @Path("campaignId") campaignId: Int): Response<LiveSessionState>

    @POST("api/Session/StartSession")
    suspend fun startSession(@Body request: StartSessionRequest): Response<SessionActionResponse>

    @POST("api/Session/AdjustHp")
    suspend fun adjustHp(@Body request: AdjustHpRequest): Response<SessionActionResponse>

    @POST("api/Session/SetCondition")
    suspend fun setCondition(@Body request: SetConditionRequest): Response<SessionActionResponse>

    @POST("api/Session/GiveItem")
    suspend fun giveItem(@Body request: GiveItemRequest): Response<SessionActionResponse>

    @POST("api/Session/GiveItemToAll")
    suspend fun giveItemToAll(@Body request: GiveItemToAllRequest): Response<SessionActionResponse>

    @POST("api/Session/LongRest")
    suspend fun longRest(@Body request: SimpleSessionRequest): Response<SessionActionResponse>

    @POST("api/Session/EndSession")
    suspend fun endSession(@Body request: SimpleSessionRequest): Response<EndSessionResponse>

    @POST("api/Session/StartEncounter")
    suspend fun startEncounter(@Body request: StartEncounterRequest): Response<SessionActionResponse>

    @POST("api/Session/AddMonsters")
    suspend fun addMonsters(@Body request: AddMonstersRequest): Response<SessionActionResponse>

    @POST("api/Session/SetInitiative")
    suspend fun setInitiative(@Body request: SetInitiativeRequest): Response<SessionActionResponse>

    @POST("api/Session/BeginCombat")
    suspend fun beginCombat(@Body request: SimpleSessionRequest): Response<SessionActionResponse>

    @POST("api/Session/NextTurn")
    suspend fun nextTurn(@Body request: SimpleSessionRequest): Response<SessionActionResponse>

    @POST("api/Session/AdjustMonsterHp")
    suspend fun adjustMonsterHp(@Body request: AdjustMonsterHpRequest): Response<SessionActionResponse>

    @POST("api/Session/SetMonsterCondition")
    suspend fun setMonsterCondition(@Body request: SetMonsterConditionRequest): Response<SessionActionResponse>

    @POST("api/Session/EndCombat")
    suspend fun endCombat(@Body request: SimpleSessionRequest): Response<SessionActionResponse>

    @POST("api/Session/MarkNoticesSeen")
    suspend fun markNoticesSeen(@Body request: MarkNoticesSeenRequest): Response<SessionActionResponse>
}
