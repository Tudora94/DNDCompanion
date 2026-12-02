package com.tudorEnterprises.bagofholding.dataStorage.tables

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.tudorEnterprises.bagofholding.dataModels.responses.ItemSectionResponse

private val gson = Gson()
private val sectionListType = object : TypeToken<List<ItemSectionResponse>>() {}.type

fun sectionsToJson(sections: List<ItemSectionResponse>?): String = gson.toJson(sections ?: emptyList<ItemSectionResponse>())

/** The item's sections in display order. Empty if none were stored or the JSON can't be read. */
fun InventoryItemData.sections(): List<ItemSectionResponse> {
    if (sectionsJson.isNullOrBlank()) return emptyList()
    return try {
        gson.fromJson<List<ItemSectionResponse>>(sectionsJson, sectionListType)
            .sortedWith(compareBy({ it.sortOrder }, { it.id }))
    } catch (ex: Exception) {
        emptyList()
    }
}
