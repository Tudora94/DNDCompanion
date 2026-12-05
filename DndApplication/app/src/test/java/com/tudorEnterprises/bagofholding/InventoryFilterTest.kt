package com.tudorEnterprises.bagofholding

import com.tudorEnterprises.bagofholding.dataModels.responses.ItemSectionResponse
import com.tudorEnterprises.bagofholding.dataStorage.tables.InventoryFilter
import com.tudorEnterprises.bagofholding.dataStorage.tables.InventoryItemData
import com.tudorEnterprises.bagofholding.dataStorage.tables.filteredBy
import com.tudorEnterprises.bagofholding.dataStorage.tables.sectionsToJson
import com.tudorEnterprises.bagofholding.dataStorage.tables.unrevealedCount
import org.junit.Assert.assertEquals
import org.junit.Test

class InventoryFilterTest {
    private val unassigned = InventoryItemData(itemId = 1, campaignId = 1, characterId = null, itemName = "Lantern")
    private val held = InventoryItemData(itemId = 2, campaignId = 1, characterId = 9, itemName = "Amulet")
    private val items = listOf(unassigned, held)

    @Test
    fun tabsSplitByHolder() {
        assertEquals(items, items.filteredBy(InventoryFilter.All))
        assertEquals(listOf(unassigned), items.filteredBy(InventoryFilter.Unassigned))
        assertEquals(listOf(held), items.filteredBy(InventoryFilter.Held))
    }

    @Test
    fun countsOnlyUnrevealedSections() {
        val sections = listOf(
            ItemSectionResponse(id = 1, itemId = 2, sortOrder = 0, title = "Effect", body = "", isRevealed = true),
            ItemSectionResponse(id = 2, itemId = 2, sortOrder = 1, title = "Curse", body = "", isRevealed = false),
            ItemSectionResponse(id = 3, itemId = 2, sortOrder = 2, title = "Maker", body = "", isRevealed = false),
        )
        assertEquals(2, held.copy(sectionsJson = sectionsToJson(sections)).unrevealedCount())
        assertEquals(0, held.unrevealedCount())
    }
}
