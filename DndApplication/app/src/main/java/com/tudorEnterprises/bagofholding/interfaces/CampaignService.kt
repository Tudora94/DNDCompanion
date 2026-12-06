package com.tudorEnterprises.bagofholding.interfaces

import com.tudorEnterprises.bagofholding.dataModels.requests.ArchiveCampaignRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.AwardLevelRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.CreateCampaignRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.RemovePlayerRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.RenameCampaignRequest
import com.tudorEnterprises.bagofholding.dataModels.responses.CampaignActionResponse
import com.tudorEnterprises.bagofholding.dataModels.requests.GetRoomCodeRequest
import com.tudorEnterprises.bagofholding.dataModels.responses.BaseResponse
import com.tudorEnterprises.bagofholding.dataModels.responses.CampaignCharacterResponse
import com.tudorEnterprises.bagofholding.dataModels.responses.CreateCampaignResponse
import com.tudorEnterprises.bagofholding.dataModels.responses.GetRoomCodeResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

interface CampaignService {
    @POST("api/CampaignNew/RenameCampaign")
    suspend fun renameCampaign(@Body request: RenameCampaignRequest): Response<CampaignActionResponse>

    @POST("api/CampaignNew/ArchiveCampaign")
    suspend fun archiveCampaign(@Body request: ArchiveCampaignRequest): Response<CampaignActionResponse>

    @POST("api/CampaignNew/RemovePlayer")
    suspend fun removePlayer(@Body request: RemovePlayerRequest): Response<CampaignActionResponse>

    @POST("api/CampaignNew/AwardLevel")
    suspend fun awardLevel(@Body request: AwardLevelRequest): Response<CampaignActionResponse>

    @POST("api/CampaignNew/CreateCampaign")
    suspend fun createCampaign(@Body request: CreateCampaignRequest): Response<CreateCampaignResponse>

    @GET("api/CampaignNew/GetCampaigns/{userId}")
    suspend fun getCampaignsForUser(@Path("userId") userId: Int): Response<List<CreateCampaignResponse>?>

    @DELETE("api/CampaignNew/DeleteCampaign/userId/{userId}/campaignId/{campaignId}")
    suspend fun deleteCampaignById(@Path("userId") userId: Int, @Path("campaignId") campaignId: Int): Response<BaseResponse>

    @GET("api/CampaignNew/GetCampaignCode/{campaignId}")
    suspend fun getCampaignCode(@Path("campaignId") campaignId: Int) : Response<GetRoomCodeResponse>

    @POST("api/CampaignNew/GenerateCampaignCode")
    suspend fun generateRoomCode(@Body request: GetRoomCodeRequest) : Response<GetRoomCodeResponse>

    @GET("api/CampaignNew/GetPlayers/{campaignId}")
    suspend fun getPlayers(@Path("campaignId") campaignId: Int): Response<List<CampaignCharacterResponse>>
}