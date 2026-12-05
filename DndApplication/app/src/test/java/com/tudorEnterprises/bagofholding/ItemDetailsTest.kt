package com.tudorEnterprises.bagofholding

import com.google.gson.Gson
import com.tudorEnterprises.bagofholding.dataModels.ChargeRecovery
import com.tudorEnterprises.bagofholding.dataModels.ItemCategory
import com.tudorEnterprises.bagofholding.dataModels.ItemDetails
import com.tudorEnterprises.bagofholding.dataModels.ItemRarity
import com.tudorEnterprises.bagofholding.dataModels.UseEffect
import com.tudorEnterprises.bagofholding.dataModels.cleaned
import com.tudorEnterprises.bagofholding.dataModels.responses.InventoryItemResponse
import com.tudorEnterprises.bagofholding.dataModels.responses.LibraryItemResponse
import com.tudorEnterprises.bagofholding.dataModels.statLine
import com.tudorEnterprises.bagofholding.dataModels.summary
import com.tudorEnterprises.bagofholding.dataStorage.tables.CampaignCharactersData
import com.tudorEnterprises.bagofholding.dataStorage.tables.InventoryItemData
import com.tudorEnterprises.bagofholding.dataStorage.tables.details
import com.tudorEnterprises.bagofholding.dataStorage.tables.detailsToJson
import com.tudorEnterprises.bagofholding.ui.dialogs.matching
import com.tudorEnterprises.bagofholding.ui.dialogs.usedInLine
import com.tudorEnterprises.bagofholding.ui.screens.chargesText
import com.tudorEnterprises.bagofholding.ui.screens.deleteItemWarning
import com.tudorEnterprises.bagofholding.ui.screens.giveAwayTargets
import com.tudorEnterprises.bagofholding.ui.screens.rechargeText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemDetailsTest {

    @Test
    fun responseFromAnOlderServerHasDefaultDetails() {
        val response = Gson().fromJson("""{"id":4,"campaignId":1,"itemName":"Rope","updateTime":5}""", InventoryItemResponse::class.java)
        assertNull(response.details)
        val stored = InventoryItemData(4, 1, null, "Rope", detailsJson = detailsToJson(response.details))
        assertEquals(ItemDetails(), stored.details())
    }

    @Test
    fun detailsRoundTripThroughTheCache() {
        val details = ItemDetails(shownName = "Plain ring", nameRevealed = false, category = 3, rarity = 3, attunement = true, maxCharges = 7, charges = 2, chargeRecovery = 1)
        val stored = InventoryItemData(1, 1, null, "Ring of Spell Storing", detailsJson = detailsToJson(details))
        assertEquals(details, stored.details())
        assertTrue(stored.details().isUnidentified)
    }

    @Test
    fun unreadableCachedDetailsFallBackToDefaults() {
        assertEquals(ItemDetails(), InventoryItemData(1, 1, null, "X", detailsJson = "not json").details())
    }

    @Test
    fun partialServerDetailsKeepDefaults() {
        val details = Gson().fromJson("""{"category":1,"damage":"1d8 slashing"}""", ItemDetails::class.java)
        assertTrue(details.nameRevealed)
        assertEquals(1, details.quantity)
        assertFalse(details.hasCharges)
    }

    @Test
    fun cleaningDropsFieldsThatDoNotApplyToTheCategory() {
        val messy = ItemDetails(category = ItemCategory.Armour.value, damage = "1d6", properties = "Light", armorClass = 14, useEffect = 1, useRoll = "2d4")
        val clean = messy.cleaned()
        assertNull(clean.damage)
        assertNull(clean.properties)
        assertEquals(14, clean.armorClass)
        assertEquals(0, clean.useEffect)
        assertNull(clean.useRoll)
    }

    @Test
    fun cleaningTidiesTextQuantityAndCharges() {
        val clean = ItemDetails(category = 1, shownName = "  ", damage = " 1d8 slashing ", quantity = 0, maxCharges = 3, charges = 9, chargeRecovery = 2).cleaned()
        assertNull(clean.shownName)
        assertTrue("no shown name means players see the real one", clean.nameRevealed)
        assertEquals("1d8 slashing", clean.damage)
        assertEquals(1, clean.quantity)
        assertEquals(3, clean.charges)
        assertEquals(ChargeRecovery.LongRest.value, clean.chargeRecovery)
    }

    @Test
    fun aNewItemStartsWithFullCharges() {
        assertEquals(5, ItemDetails(maxCharges = 5, charges = 1).cleaned(refill = true).charges)
    }

    @Test
    fun noMaxChargesMeansNoCharges() {
        val clean = ItemDetails(maxCharges = 0, charges = 2, chargeRecovery = 1).cleaned()
        assertNull(clean.maxCharges)
        assertNull(clean.charges)
        assertEquals(0, clean.chargeRecovery)
    }

    @Test
    fun aShownNameKeepsTheItemUnidentified() {
        val clean = ItemDetails(shownName = "Plain ring", nameRevealed = false).cleaned()
        assertEquals("Plain ring", clean.shownName)
        assertTrue(clean.isUnidentified)
    }

    @Test
    fun summaryAndStatLines() {
        val sword = ItemDetails(category = ItemCategory.Weapon.value, rarity = ItemRarity.VeryRare.value, attunement = true, damage = "1d8 slashing", properties = "Versatile")
        assertEquals("Weapon · Very rare · Attunement", sword.summary())
        assertEquals("1d8 slashing · Versatile", sword.statLine())
        assertEquals("AC 14", ItemDetails(category = ItemCategory.Armour.value, armorClass = 14).statLine())
        assertEquals("Heals 2d4+2", ItemDetails(category = ItemCategory.Consumable.value, useEffect = UseEffect.Heals.value, useRoll = "2d4+2").statLine())
        assertEquals("Gear · ×50", ItemDetails(category = ItemCategory.Gear.value, quantity = 50).summary())
        assertEquals("", ItemDetails().summary())
    }

    @Test
    fun chargeText() {
        val wand = ItemDetails(maxCharges = 7, charges = 3, chargeRecovery = ChargeRecovery.Dawn.value)
        assertEquals("3 of 7 charges", chargesText(wand))
        assertEquals("Recharges at dawn", rechargeText(wand))
        assertEquals("Doesn't recharge", rechargeText(wand.copy(chargeRecovery = 0)))
    }

    @Test
    fun librarySearchMatchesNamesAndText() {
        val library = listOf(
            LibraryItemResponse(1, "Ring of Spell Storing", details = ItemDetails(shownName = "Plain silver ring")),
            LibraryItemResponse(2, "Potion of Healing", itemDescription = "A red, glittering liquid"),
        )
        assertEquals(listOf(1), library.matching("SILVER").map { it.id })
        assertEquals(listOf(2), library.matching("glitter").map { it.id })
        assertEquals(2, library.matching("  ").size)
        assertEquals("Used in Frostmaw, The Sunken Keep", usedInLine(listOf("Frostmaw", "The Sunken Keep")))
        assertEquals("Not in any campaign yet", usedInLine(null))
    }

    @Test
    fun giveAwayListsEveryoneElse() {
        fun character(id: Int, playerId: Int?, name: String) = CampaignCharactersData(id, "1", 1, playerId, name)
        val party = listOf(character(1, 10, "Wren"), character(2, 11, "bram"), character(3, null, "No character"), character(4, 12, "Ash"))
        assertEquals(listOf("Ash", "bram"), giveAwayTargets(party, myCharacterId = 10).map { it.characterName })
    }

    @Test
    fun deleteWarningSaysWhoLosesTheItem() {
        assertTrue(deleteItemWarning("Wren", true).startsWith("Wren holds this item"))
        assertTrue(deleteItemWarning(null, true).startsWith("A player holds"))
        assertTrue(deleteItemWarning(null, false).startsWith("Nobody holds it"))
    }
}
