package com.tudorEnterprises.bagofholding

import com.google.gson.Gson
import com.tudorEnterprises.bagofholding.dataModels.ChargeRecovery
import com.tudorEnterprises.bagofholding.dataModels.CombatantState
import com.tudorEnterprises.bagofholding.dataModels.ItemCategory
import com.tudorEnterprises.bagofholding.dataModels.ItemRarity
import com.tudorEnterprises.bagofholding.dataModels.UseEffect
import com.tudorEnterprises.bagofholding.dataModels.cleaned
import com.tudorEnterprises.bagofholding.constants.ItemType
import com.tudorEnterprises.bagofholding.constants.STANDARD_CONDITIONS
import com.tudorEnterprises.bagofholding.objects.InventoryItem
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic
import com.tudorEnterprises.bagofholding.objects.RulesText
import com.tudorEnterprises.bagofholding.objects.SrdConditions
import com.tudorEnterprises.bagofholding.objects.SrdItem
import com.tudorEnterprises.bagofholding.objects.SrdItemKind
import com.tudorEnterprises.bagofholding.objects.SrdItems
import com.tudorEnterprises.bagofholding.wizard.GetRulesResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Condition rules text and the SRD item catalogue (#137). `screenshots/srd-reference-sample.json` holds real entries copied from
 * `SQL/SeedSrd521Reference.sql`: every condition and a handful of equipment and magic items.
 */
class SrdReferenceTest {
    private val entries = Gson().fromJson(
        javaClass.classLoader!!.getResource("screenshots/srd-reference-sample.json")!!.readText(), GetRulesResponse::class.java,
    ).entries
    private val conditions = SrdConditions.parse(entries)
    private val items = SrdItems.parse(entries, SrdItemKind.Equipment) + SrdItems.parse(entries, SrdItemKind.MagicItem)
    private fun item(kind: SrdItemKind, key: String): SrdItem = items.first { it.kind == kind && it.key == key }
    private fun gear(key: String) = SrdItems.toInventoryItem(item(SrdItemKind.Equipment, key))
    private fun magic(key: String) = SrdItems.toInventoryItem(item(SrdItemKind.MagicItem, key))

    @Test
    fun everyStandardConditionHasSrdRulesText() {
        assertEquals(15, conditions.size)
        STANDARD_CONDITIONS.forEach { name ->
            val c = SrdConditions.find(conditions, name)
            assertNotNull(name, c)
            assertTrue(name, c!!.description.isNotBlank())
        }
    }

    @Test
    fun findIgnoresCaseAndBracketsAndKnowsCustomConditions() {
        assertEquals("prone", SrdConditions.find(conditions, "PRONE")?.key)
        assertEquals("exhaustion", SrdConditions.find(conditions, "Exhaustion (2)")?.key)
        assertNull(SrdConditions.find(conditions, "Blessed"))
        assertNull(SrdConditions.find(conditions, " "))
    }

    @Test
    fun rulesTextSplitsBoldRunsAndLines() {
        val paragraphs = RulesText.paragraphs(SrdConditions.find(conditions, "Blinded")!!.description)
        assertEquals(3, paragraphs.size)
        assertEquals(RulesText.Run("Can't See.", true), paragraphs[1][0])
        assertFalse(paragraphs[1][1].bold)
        assertEquals(listOf(RulesText.Run("a ", false), RulesText.Run("b", true), RulesText.Run(" c **d", false)), RulesText.runs("a **b** c **d"))
        assertEquals(emptyList<List<RulesText.Run>>(), RulesText.paragraphs("\n  \n"))
    }

    @Test
    fun turnOrderShowsTagsOnlyForSomeoneStillInTheFight() {
        val base = CombatantState(1, 0, 11, "Thalia", 21, 2, 38, 52, conditions = listOf("Prone"))
        assertTrue(LiveSessionLogic.showsConditionTags(base))
        assertFalse(LiveSessionLogic.showsConditionTags(base.copy(conditions = emptyList())))
        assertFalse(LiveSessionLogic.showsConditionTags(base.copy(hp = 0)))
        assertFalse(LiveSessionLogic.showsConditionTags(base.copy(fate = LiveSessionLogic.Fate.entries.first().value)))
    }

    @Test
    fun searchNeedsAQueryAndListsNamesStartingWithItFirst() {
        assertEquals(emptyList<SrdItem>() to false, SrdItems.search(items, " "))
        val (shields, _) = SrdItems.search(items, "shield")
        assertEquals(listOf(SrdItemKind.Equipment, SrdItemKind.MagicItem), shields.map { it.kind })
        val (potions, _) = SrdItems.search(items, "heal")
        assertEquals(listOf("Potion of Healing", "Potions of Healing"), potions.map { it.name })
        val (limited, more) = SrdItems.search(items, "a", limit = 3)
        assertEquals(3, limited.size)
        assertTrue(more)
    }

    @Test
    fun weaponsArmourAndPacksAreMadeLikeStartingEquipment() {
        val sword = gear("longsword")
        assertEquals("Longsword", sword.name)
        assertEquals(ItemCategory.Weapon.value, sword.details.category)
        assertEquals("1d8 slashing", sword.details.damage)
        assertEquals("Versatile", sword.details.properties)
        assertEquals("Martial Melee Weapons · 1d8 slashing · 15 gp", sword.description)
        assertEquals("Finesse, Light, Thrown", gear("dagger").details.properties)

        val mail = gear("chain-mail")
        assertEquals(ItemCategory.Armour.value, mail.details.category)
        assertEquals(16, mail.details.armorClass)
        assertNull(mail.details.damage)
        assertEquals(2, gear("shield").details.armorClass)

        assertEquals(20, gear("arrows").details.quantity)
        val pack = gear("explorers-pack")
        assertEquals(ItemCategory.Gear.value, pack.details.category)
        assertTrue(pack.detail, pack.detail.endsWith("Contains: Backpack, Bedroll, 2 × Oil, 10 × Rations, Rope, Tinderbox, 10 × Torch, Waterskin."))
    }

    @Test
    fun aHealingPotionHealsWhenUsed() {
        val potion = gear("potion-of-healing")
        assertEquals(ItemCategory.Consumable.value, potion.details.category)
        assertEquals(UseEffect.Heals.value, potion.details.useEffect)
        assertEquals("2d4+2", potion.details.useRoll)
        assertTrue(potion.detail.contains("regains 2d4 + 2 Hit Points"))
    }

    @Test
    fun magicItemsGetRarityAttunementBonusAndCharges() {
        val bag = magic("bag-of-holding")
        assertEquals(ItemCategory.Wondrous.value, bag.details.category)
        assertEquals(ItemRarity.Uncommon.value, bag.details.rarity)
        assertFalse(bag.details.attunement)
        assertTrue(bag.detail, bag.detail.startsWith("This bag has an interior space"))

        val ring = magic("ring-of-protection")
        assertTrue(ring.details.attunement)
        assertEquals(ItemRarity.Rare.value, ring.details.rarity)
        assertEquals("You gain a +1 bonus to Armor Class and saving throws while wearing this ring.", ring.detail)

        val weapon = magic("weapon-1")
        assertEquals(ItemCategory.Weapon.value, weapon.details.category)
        assertEquals(1, weapon.details.magicBonus)
        assertTrue(weapon.detail, weapon.detail.startsWith("You have a +1 bonus"))
        val avenger = magic("holy-avenger")
        assertEquals(3, avenger.details.magicBonus)
        assertEquals(ItemRarity.Legendary.value, avenger.details.rarity)
        assertTrue(avenger.detail.endsWith("Requires attunement by a Paladin."))
        assertEquals(0, magic("armor-1").details.magicBonus)

        val wand = magic("wand-of-magic-missiles")
        assertEquals(7, wand.details.maxCharges)
        assertEquals(7, wand.details.charges)
        assertEquals(ChargeRecovery.Dawn.value, wand.details.chargeRecovery)
        assertNull(magic("potions-of-healing").details.rarity)
    }

    @Test
    fun startingFromAnItemKeepsTheTypeAndSurvivesTheFormsCleanUp() {
        val base = InventoryItem(itemType = ItemType.QUEST_ITEM)
        val filled = SrdItems.toInventoryItem(item(SrdItemKind.Equipment, "longsword"), base)
        assertEquals(ItemType.QUEST_ITEM, filled.itemType)
        val cleaned = filled.details.cleaned(refill = true)
        assertEquals("1d8 slashing", cleaned.damage)
        assertEquals(SrdItems.rarity("Very Rare (+3)"), ItemRarity.VeryRare)
        assertNull(SrdItems.rarity("Rarity Varies"))
        assertEquals("Body.", SrdItems.magicRulesText("Wondrous Item  \n Uncommon (+1)  \n Body."))
    }
}
