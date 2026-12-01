package com.tudorEnterprises.dndapp.objects

import com.tudorEnterprises.dndapp.constants.ItemType
import com.tudorEnterprises.dndapp.dataModels.requests.NewItemSection

data class InventoryItem(
    var name: String = "",
    var description: String = "",
    var detail: String = "",
    var itemType: ItemType = ItemType.ITEM,
    var sections: List<NewItemSection> = emptyList()
)
