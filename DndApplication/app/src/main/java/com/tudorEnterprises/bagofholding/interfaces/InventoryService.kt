package com.tudorEnterprises.bagofholding.interfaces

import com.tudorEnterprises.bagofholding.dataModels.requests.AddItemSectionRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.AddItemToPlayerRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.SetSectionRevealedRequest
import com.tudorEnterprises.bagofholding.dataModels.responses.AddItemSectionResponse
import com.tudorEnterprises.bagofholding.dataModels.requests.CreateItemRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.GiveItemToCampaignRequest
import com.tudorEnterprises.bagofholding.dataModels.responses.BaseResponse
import com.tudorEnterprises.bagofholding.dataModels.responses.CreateItemResponse
import com.tudorEnterprises.bagofholding.dataModels.responses.getInventoryItemResponse
import com.tudorEnterprises.bagofholding.dataModels.requests.UpdateItemRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.SetNameRevealedRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.ItemChargeRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.GiveItemToCharacterRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.AddLibraryItemToCampaignRequest
import com.tudorEnterprises.bagofholding.dataModels.responses.GetLibraryResponse
import com.tudorEnterprises.bagofholding.dataModels.responses.ItemChargeResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.PUT
import retrofit2.http.POST
import retrofit2.http.Path


interface InventoryService {

    @POST("api/Inventory/CreateInventoryItem")
    suspend fun createInventoryItem(@Body request: CreateItemRequest): Response<CreateItemResponse>

    @GET("api/Inventory/GetCampaignInventory/{userId}/{campaignId}")
    suspend fun getItemsForCampaign(
        @Path("campaignId") campaignId: Int, @Path("userId") userId: Int
    ): Response<getInventoryItemResponse>

    @DELETE("api/Inventory/DeleteInventoryItem/{userId}/{itemId}")
    suspend fun deleteItemById(
        @Path("userId") userId: Int, @Path("itemId") itemId: Int
    ): Response<BaseResponse>

    @GET("api/Inventory/GetPlayerItems/{userId}/{characterId}/{campaignId}")
    suspend fun getItemsForPlayer(
        @Path("characterId") characterId: Int?,
        @Path("userId") userId: Int,
        @Path("campaignId") campaignId: Int
    ): Response<getInventoryItemResponse>

    @PATCH("api/Inventory/AddItemToPlayer")
    suspend fun addItemToPlayer(
        @Body request: AddItemToPlayerRequest
    ): Response<BaseResponse>

    @POST("api/Inventory/GiveItemToCampaign")
    suspend fun giveItemToCampaign(@Body request: GiveItemToCampaignRequest): Response<BaseResponse>

    @POST("api/Inventory/AddItemSection")
    suspend fun addItemSection(@Body request: AddItemSectionRequest): Response<AddItemSectionResponse>

    @PATCH("api/Inventory/SetSectionRevealed")
    suspend fun setSectionRevealed(@Body request: SetSectionRevealedRequest): Response<BaseResponse>

    @DELETE("api/Inventory/DeleteItemSection/{userId}/{sectionId}/{updateTime}")
    suspend fun deleteItemSection(
        @Path("userId") userId: Int,
        @Path("sectionId") sectionId: Int,
        @Path("updateTime") updateTime: Long
    ): Response<BaseResponse>

    @PUT("api/Inventory/UpdateInventoryItem")
    suspend fun updateInventoryItem(@Body request: UpdateItemRequest): Response<BaseResponse>

    @PATCH("api/Inventory/SetNameRevealed")
    suspend fun setNameRevealed(@Body request: SetNameRevealedRequest): Response<BaseResponse>

    @PATCH("api/Inventory/UseCharge")
    suspend fun useCharge(@Body request: ItemChargeRequest): Response<ItemChargeResponse>

    @PATCH("api/Inventory/RefillCharges")
    suspend fun refillCharges(@Body request: ItemChargeRequest): Response<ItemChargeResponse>

    @PATCH("api/Inventory/GiveItemToCharacter")
    suspend fun giveItemToCharacter(@Body request: GiveItemToCharacterRequest): Response<BaseResponse>

    @GET("api/Inventory/GetLibrary/{userId}")
    suspend fun getLibrary(@Path("userId") userId: Int): Response<GetLibraryResponse>

    @POST("api/Inventory/AddLibraryItemToCampaign")
    suspend fun addLibraryItemToCampaign(@Body request: AddLibraryItemToCampaignRequest): Response<CreateItemResponse>
}