package com.tudorEnterprises.bagofholding.interfaces

import com.tudorEnterprises.bagofholding.dataModels.requests.CopyEncounterToCampaignRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.SavePreparedEncounterRequest
import com.tudorEnterprises.bagofholding.dataModels.responses.GetPreparedEncountersResponse
import com.tudorEnterprises.bagofholding.dataModels.responses.PrepActionResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

interface PrepService {
    @GET("api/Prep/GetPreparedEncounters/{userId}/{campaignId}")
    suspend fun getPreparedEncounters(@Path("userId") userId: Int, @Path("campaignId") campaignId: Int): Response<GetPreparedEncountersResponse>

    @GET("api/Prep/GetLibraryEncounters/{userId}")
    suspend fun getLibraryEncounters(@Path("userId") userId: Int): Response<GetPreparedEncountersResponse>

    @POST("api/Prep/CopyEncounterToCampaign")
    suspend fun copyEncounterToCampaign(@Body request: CopyEncounterToCampaignRequest): Response<PrepActionResponse>

    @POST("api/Prep/SavePreparedEncounter")
    suspend fun savePreparedEncounter(@Body request: SavePreparedEncounterRequest): Response<PrepActionResponse>

    @DELETE("api/Prep/DeletePreparedEncounter/{userId}/{id}")
    suspend fun deletePreparedEncounter(@Path("userId") userId: Int, @Path("id") id: Int): Response<PrepActionResponse>
}
