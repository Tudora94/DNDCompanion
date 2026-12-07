package com.tudorEnterprises.bagofholding.interfaces

import com.tudorEnterprises.bagofholding.dataModels.CopyNpcRequest
import com.tudorEnterprises.bagofholding.dataModels.GetKnownNpcsResponse
import com.tudorEnterprises.bagofholding.dataModels.GetMonstersResponse
import com.tudorEnterprises.bagofholding.dataModels.GetNpcsResponse
import com.tudorEnterprises.bagofholding.dataModels.GmActionResponse
import com.tudorEnterprises.bagofholding.dataModels.NpcRequest
import com.tudorEnterprises.bagofholding.dataModels.SaveMonsterRequest
import com.tudorEnterprises.bagofholding.dataModels.SaveNpcRequest
import com.tudorEnterprises.bagofholding.dataModels.SetNpcSectionRevealedRequest
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path

interface GmService {
    @GET("api/Gm/GetNpcs/{userId}")
    suspend fun getNpcs(@Path("userId") userId: Int): Response<GetNpcsResponse>

    @POST("api/Gm/SaveNpc")
    suspend fun saveNpc(@Body request: SaveNpcRequest): Response<GmActionResponse>

    @PATCH("api/Gm/IntroduceNpc")
    suspend fun introduceNpc(@Body request: NpcRequest): Response<GmActionResponse>

    @PATCH("api/Gm/RevealNpcName")
    suspend fun revealNpcName(@Body request: NpcRequest): Response<GmActionResponse>

    @PATCH("api/Gm/HealNpc")
    suspend fun healNpc(@Body request: NpcRequest): Response<GmActionResponse>

    @PATCH("api/Gm/SetNpcSectionRevealed")
    suspend fun setNpcSectionRevealed(@Body request: SetNpcSectionRevealedRequest): Response<GmActionResponse>

    @POST("api/Gm/CopyNpc")
    suspend fun copyNpc(@Body request: CopyNpcRequest): Response<GmActionResponse>

    @PATCH("api/Gm/MoveNpcToCampaign")
    suspend fun moveNpcToCampaign(@Body request: com.tudorEnterprises.bagofholding.dataModels.MoveNpcToCampaignRequest): Response<GmActionResponse>

    @DELETE("api/Gm/DeleteNpc/{userId}/{npcId}")
    suspend fun deleteNpc(@Path("userId") userId: Int, @Path("npcId") npcId: Int): Response<GmActionResponse>

    @GET("api/Gm/GetKnownNpcs/{userId}/{campaignId}")
    suspend fun getKnownNpcs(@Path("userId") userId: Int, @Path("campaignId") campaignId: Int): Response<GetKnownNpcsResponse>

    @GET("api/Gm/GetMonsters/{userId}")
    suspend fun getMonsters(@Path("userId") userId: Int): Response<GetMonstersResponse>

    @POST("api/Gm/SaveMonster")
    suspend fun saveMonster(@Body request: SaveMonsterRequest): Response<GmActionResponse>

    @DELETE("api/Gm/DeleteMonster/{userId}/{monsterId}")
    suspend fun deleteMonster(@Path("userId") userId: Int, @Path("monsterId") monsterId: Int): Response<GmActionResponse>
}
