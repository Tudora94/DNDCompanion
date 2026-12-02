package com.tudorEnterprises.dndapp.interfaces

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

    @POST("api/Session/MarkNoticesSeen")
    suspend fun markNoticesSeen(@Body request: MarkNoticesSeenRequest): Response<SessionActionResponse>
}
