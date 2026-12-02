package com.tudorEnterprises.bagofholding.dataModels.requests

data class CreateItemRequest (val userId : Int,
                              val updateTime: Long,
                              val campaignId: Int,
                              val itemName: String,
                              val itemDescription: String,
                              val itemDetail: String,
                              val itemType: Int = 0,
                              val sections: List<NewItemSection> = emptyList())

data class NewItemSection(
    val title: String = "",
    val body: String = "",
    val isRevealed: Boolean = false
)
