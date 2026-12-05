package com.tudorEnterprises.bagofholding.dataModels.requests

import com.tudorEnterprises.bagofholding.dataModels.ItemDetails

data class CreateItemRequest (val userId : Int,
                              val updateTime: Long,
                              val campaignId: Int?,
                              val itemName: String,
                              val itemDescription: String,
                              val itemDetail: String,
                              val itemType: Int = 0,
                              val sections: List<NewItemSection> = emptyList(),
                              val details: ItemDetails? = null,
                              /** With a campaign: also keep a copy in the GM's library. */
                              val saveToLibrary: Boolean = false)

data class UpdateItemRequest(
    val userId: Int,
    val updateTime: Long,
    val itemId: Int,
    val itemName: String,
    val itemDescription: String,
    val itemDetail: String,
    val itemType: Int,
    val details: ItemDetails,
)

data class SetNameRevealedRequest(val userId: Int, val updateTime: Long, val itemId: Int, val isRevealed: Boolean)

data class ItemChargeRequest(val userId: Int, val updateTime: Long, val itemId: Int)

data class GiveItemToCharacterRequest(val userId: Int, val updateTime: Long, val itemId: Int, val toCharacterId: Int)

data class AddLibraryItemToCampaignRequest(val userId: Int, val updateTime: Long, val libraryItemId: Int, val campaignId: Int)

data class NewItemSection(
    val title: String = "",
    val body: String = "",
    val isRevealed: Boolean = false
)
