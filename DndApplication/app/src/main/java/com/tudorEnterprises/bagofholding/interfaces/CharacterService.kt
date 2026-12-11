package com.tudorEnterprises.bagofholding.interfaces

import com.tudorEnterprises.bagofholding.dataModels.requests.AddPlayerToCampaignRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.CreateCharacterRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.UpdateCharacterSheetRequest
import com.tudorEnterprises.bagofholding.dataModels.responses.GetCharacterSheetResponse
import com.tudorEnterprises.bagofholding.dataModels.responses.AddPlayerToCampaignResponse
import com.tudorEnterprises.bagofholding.dataModels.responses.BaseResponse
import com.tudorEnterprises.bagofholding.dataModels.responses.CreateCharacterResponse
import com.tudorEnterprises.bagofholding.dataModels.responses.GetCharacterResponse
import com.tudorEnterprises.bagofholding.wizard.CreateCharacterFromBuildRequest
import com.tudorEnterprises.bagofholding.wizard.CreateCharacterFromBuildResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

interface CharacterService {
    @POST("api/Player/CreatePlayer")
    suspend fun createCharacter(@Body request: CreateCharacterRequest): Response<CreateCharacterResponse>

    /** Creates a character from the creation wizard: character, sheet and every choice, optionally joining a campaign. */
    @POST("api/Player/CreateCharacterFromBuild")
    suspend fun createCharacterFromBuild(@Body request: CreateCharacterFromBuildRequest): Response<CreateCharacterFromBuildResponse>

    @GET("api/Player/GetPlayers/{userId}")
    suspend fun getCharactersForUser(@Path("userId") userId: Int): Response<GetCharacterResponse>

    @DELETE("api/Player/DeleteCharacter/userId/{userId}/characterId/{characterId}/updateTime/{updateTime}")
    suspend fun deleteCharacterById(@Path("userId") userId: Int, @Path("characterId") characterId: Int, @Path("updateTime") updateTime: Long): Response<BaseResponse>

    @PATCH("api/Player/AddPlayerToCampaign")
    suspend fun addCharacterToCampaign(@Body request: AddPlayerToCampaignRequest): Response<AddPlayerToCampaignResponse>

    @GET("api/Player/GetCharacterSheet/{userId}/{characterId}")
    suspend fun getCharacterSheet(@Path("userId") userId: Int, @Path("characterId") characterId: Int): Response<GetCharacterSheetResponse>

    @GET("api/Player/GetCharacterBuild/{userId}/{characterId}")
    suspend fun getCharacterBuild(@Path("userId") userId: Int, @Path("characterId") characterId: Int): Response<com.tudorEnterprises.bagofholding.wizard.GetCharacterBuildResponse>

    @POST("api/Player/LevelUp")
    suspend fun levelUp(@Body request: com.tudorEnterprises.bagofholding.dataModels.LevelUpRequest): Response<com.tudorEnterprises.bagofholding.dataModels.LevelUpResponse>

    @POST("api/Player/SetSpellSlotsUsed")
    suspend fun setSpellSlotsUsed(@Body request: com.tudorEnterprises.bagofholding.dataModels.requests.SetSpellSlotsUsedRequest): Response<BaseResponse>

    @POST("api/Player/SetCharacterSpells")
    suspend fun setCharacterSpells(@Body request: com.tudorEnterprises.bagofholding.dataModels.requests.SetCharacterSpellsRequest): Response<BaseResponse>

    @PUT("api/Player/UpdateCharacterSheet")
    suspend fun updateCharacterSheet(@Body request: UpdateCharacterSheetRequest): Response<BaseResponse>
}