package com.tudorEnterprises.bagofholding.dataModels.responses

import com.tudorEnterprises.bagofholding.dataModels.ItemDetails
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
    val hiddenSectionCount: Int = 0,
    val details: ItemDetails? = null,
    /** The library item this was copied from (GM only). */
    val libraryItemId: Int? = null,
)

/** A library item: like a campaign item, plus the campaigns that have a copy. */
data class LibraryItemResponse(
    val id: Int,
    val itemName: String,
    val itemDescription: String? = "",
    val itemDetail: String? = "",
    val itemType: Int = 0,
    val sections: List<ItemSectionResponse>? = null,
    val details: ItemDetails? = null,
    val usedIn: List<String>? = null,
)

data class GetLibraryResponse(val success: Boolean = false, val message: String? = "", val items: List<LibraryItemResponse>? = null)

data class ItemChargeResponse(val success: Boolean = false, val message: String? = "", val charges: Int = 0)
data class ItemSectionResponse(
    val id: Int,
    val itemId: Int,
    val sortOrder: Int,
    val title: String,
    val body: String,
    val isRevealed: Boolean
)
