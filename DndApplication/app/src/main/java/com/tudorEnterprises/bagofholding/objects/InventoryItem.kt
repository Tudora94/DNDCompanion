package com.tudorEnterprises.bagofholding.objects

import com.tudorEnterprises.bagofholding.constants.ItemType
import com.tudorEnterprises.bagofholding.dataModels.requests.NewItemSection

data class InventoryItem(
    var name: String = "",
    var description: String = "",
    var detail: String = "",
    var itemType: ItemType = ItemType.ITEM,
    var sections: List<NewItemSection> = emptyList()
)
