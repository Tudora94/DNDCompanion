package com.tudorEnterprises.bagofholding

import com.tudorEnterprises.bagofholding.constants.ItemType
import com.tudorEnterprises.bagofholding.dataModels.responses.ItemSectionResponse
import com.tudorEnterprises.bagofholding.dataStorage.tables.InventoryItemData
import com.tudorEnterprises.bagofholding.dataStorage.tables.sections
import com.tudorEnterprises.bagofholding.dataStorage.tables.sectionsToJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InventorySectionsTest {

    private fun item(json: String?) = InventoryItemData(itemId = 1, campaignId = 1, characterId = null, itemName = "Amulet", sectionsJson = json)

    @Test
    fun sectionsRoundTripThroughJsonInDisplayOrder() {
        val stored = listOf(
            ItemSectionResponse(id = 7, itemId = 1, sortOrder = 1, title = "Curse", body = "Can't remove it", isRevealed = false),
            ItemSectionResponse(id = 3, itemId = 1, sortOrder = 0, title = "Effect", body = "+1 Wis saves", isRevealed = true)
        )

        val sections = item(sectionsToJson(stored)).sections()

        assertEquals(listOf("Effect", "Curse"), sections.map { it.title })
        assertEquals(listOf(true, false), sections.map { it.isRevealed })
    }

    @Test
    fun missingOrBrokenJsonGivesNoSections() {
        assertTrue(item(null).sections().isEmpty())
        assertTrue(item("").sections().isEmpty())
        assertTrue(item("not json").sections().isEmpty())
        assertTrue(item(sectionsToJson(null)).sections().isEmpty())
    }

    @Test
    fun itemTypeMapsServerValuesAndFallsBackToItem() {
        assertEquals(ItemType.ITEM, ItemType.fromValue(0))
        assertEquals(ItemType.QUEST_ITEM, ItemType.fromValue(1))
        assertEquals(ItemType.HANDOUT, ItemType.fromValue(2))
        assertEquals(ItemType.ITEM, ItemType.fromValue(99))
    }
}
