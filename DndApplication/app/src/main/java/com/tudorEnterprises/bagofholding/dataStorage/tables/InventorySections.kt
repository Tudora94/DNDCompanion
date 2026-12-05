package com.tudorEnterprises.bagofholding.dataStorage.tables

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.tudorEnterprises.bagofholding.dataModels.ItemDetails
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

fun detailsToJson(details: ItemDetails?): String? = details?.let { gson.toJson(it) }

/** The item's details, or defaults if none were stored (an older server) or the JSON can't be read. */
fun InventoryItemData.details(): ItemDetails = parseDetails(detailsJson)

fun parseDetails(json: String?): ItemDetails {
    if (json.isNullOrBlank()) return ItemDetails()
    return try {
        gson.fromJson(json, ItemDetails::class.java) ?: ItemDetails()
    } catch (ex: Exception) {
        ItemDetails()
    }
}

/** How many of the item's sections the players can't see yet. Only meaningful for the GM's copy. */
fun InventoryItemData.unrevealedCount(): Int = sections().count { !it.isRevealed }

/** The GM's inventory tabs. */
enum class InventoryFilter(val label: String) { All("All"), Unassigned("Unassigned"), Held("Held") }

fun List<InventoryItemData>.filteredBy(filter: InventoryFilter): List<InventoryItemData> = when (filter) {
    InventoryFilter.All -> this
    InventoryFilter.Unassigned -> filter { it.characterId == null }
    InventoryFilter.Held -> filter { it.characterId != null }
}
