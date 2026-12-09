package com.tudorEnterprises.bagofholding

import com.tudorEnterprises.bagofholding.constants.ItemType
import com.tudorEnterprises.bagofholding.dataModels.ItemCategory
import com.tudorEnterprises.bagofholding.dataModels.ItemDetails
import com.tudorEnterprises.bagofholding.dataModels.ItemRarity
import com.tudorEnterprises.bagofholding.dataModels.responses.LibraryItemResponse
import com.tudorEnterprises.bagofholding.ui.dialogs.LibraryFilter
import com.tudorEnterprises.bagofholding.ui.dialogs.filtered
import com.tudorEnterprises.bagofholding.ui.dialogs.libraryCountLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The item library's search and Type / Category / Rarity chips (#234). */
class LibraryFilterTest {
    private val ring = LibraryItemResponse(1, "Ring of Protection", details = ItemDetails(category = ItemCategory.Wondrous.value, rarity = ItemRarity.Rare.value))
    private val sword = LibraryItemResponse(2, "Longsword +1", details = ItemDetails(category = ItemCategory.Weapon.value, rarity = ItemRarity.Uncommon.value))
    private val flameTongue = LibraryItemResponse(3, "Flame Tongue", details = ItemDetails(category = ItemCategory.Weapon.value, rarity = ItemRarity.Rare.value))
    private val map = LibraryItemResponse(4, "Map of the Sunless Citadel", itemType = ItemType.HANDOUT.value)
    private val idol = LibraryItemResponse(5, "Stolen idol", itemType = ItemType.QUEST_ITEM.value, itemDescription = "Rare gold")
    private val all = listOf(ring, sword, flameTongue, map, idol)

    private fun names(filter: LibraryFilter) = all.filtered(filter).map { it.itemName }

    @Test
    fun allChipsAtAllShowsEverything() {
        assertEquals(all, all.filtered(LibraryFilter()))
    }

    @Test
    fun typeFilter() {
        assertEquals(listOf("Ring of Protection", "Longsword +1", "Flame Tongue"), names(LibraryFilter(type = ItemType.ITEM)))
        assertEquals(listOf("Stolen idol"), names(LibraryFilter(type = ItemType.QUEST_ITEM)))
        assertEquals(listOf("Map of the Sunless Citadel"), names(LibraryFilter(type = ItemType.HANDOUT)))
    }

    @Test
    fun categoryAndRarityLeaveOutItemsWithout() {
        assertEquals(listOf("Longsword +1", "Flame Tongue"), names(LibraryFilter(category = ItemCategory.Weapon)))
        // The idol's description says "Rare", but it has no rarity set, so the chip leaves it out.
        assertEquals(listOf("Ring of Protection", "Flame Tongue"), names(LibraryFilter(rarity = ItemRarity.Rare)))
        assertEquals(emptyList<String>(), names(LibraryFilter(category = ItemCategory.Armour)))
    }

    @Test
    fun filtersCombineWithEachOtherAndTheSearch() {
        assertEquals(listOf("Flame Tongue"), names(LibraryFilter(category = ItemCategory.Weapon, rarity = ItemRarity.Rare)))
        assertEquals(listOf("Flame Tongue"), names(LibraryFilter(query = "  flame ", type = ItemType.ITEM)))
        assertEquals(emptyList<String>(), names(LibraryFilter(query = "ring", category = ItemCategory.Weapon)))
        assertEquals(listOf("Stolen idol"), names(LibraryFilter(query = "rare gold")))
    }

    @Test
    fun clearingKeepsTheSearch() {
        val filter = LibraryFilter(query = "sword", type = ItemType.ITEM, rarity = ItemRarity.Uncommon)
        assertTrue(filter.hasChips)
        assertEquals(LibraryFilter(query = "sword"), filter.clearedChips())
        assertFalse(filter.clearedChips().hasChips)
    }

    @Test
    fun countLineSaysWhenItemsAreHidden() {
        assertEquals("1 item", libraryCountLine(1, 1))
        assertEquals("12 items", libraryCountLine(12, 12))
        assertEquals("Showing 3 of 12", libraryCountLine(3, 12))
        assertEquals("Showing 0 of 12", libraryCountLine(0, 12))
    }
}
