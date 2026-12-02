package com.tudorEnterprises.bagofholding.dataModels.responses

data class getInventoryItemResponse(val inventoryItems: List<InventoryItemResponse>, val message : String, val success: Boolean)
data class InventoryItemResponse(
    val id : Int,
    val campaignId: Int,
    val playerId: Int?,
    val itemName: String,
    val itemDescription: String,
    val itemDetail: String,
    val updateTime: Long,
    val itemType: Int = 0,
    // Players only receive revealed sections; the DM receives all of them.
    val sections: List<ItemSectionResponse>? = null,
    val hiddenSectionCount: Int = 0
)
data class ItemSectionResponse(
    val id: Int,
    val itemId: Int,
    val sortOrder: Int,
    val title: String,
    val body: String,
    val isRevealed: Boolean
)
