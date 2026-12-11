package com.tudorEnterprises.bagofholding

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.tudorEnterprises.bagofholding.dataModels.ItemRarity
import com.tudorEnterprises.bagofholding.objects.CrBand
import com.tudorEnterprises.bagofholding.objects.SrdItem
import com.tudorEnterprises.bagofholding.objects.SrdItemBrowse
import com.tudorEnterprises.bagofholding.objects.SrdItemKind
import com.tudorEnterprises.bagofholding.objects.SrdMonster
import com.tudorEnterprises.bagofholding.objects.SrdMonsterBrowse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Browse the SRD" filters for new items and monsters (#279). */
class SrdBrowseTest {
    private fun obj(json: String): JsonObject = JsonParser.parseString(json).asJsonObject
    private fun equipment(key: String, name: String, json: String) = SrdItem(SrdItemKind.Equipment, key, name, "", obj(json))
    private fun magic(key: String, name: String, json: String) = SrdItem(SrdItemKind.MagicItem, key, name, "", obj(json))
    private fun monster(key: String, name: String, json: String) = SrdMonster(key, name, "", obj(json))

    // Categories and rarities as seeded by SQL/SeedSrd521Reference.sql.
    private val longsword = equipment("longsword", "Longsword", """{"categories":["Martial Melee Weapons","Martial Weapons","Melee Weapons","Weapons"]}""")
    private val shield = equipment("shield", "Shield", """{"categories":["Armor","Shields"]}""")
    private val arrows = equipment("arrows", "Arrows", """{"categories":["Ammunition"]}""")
    private val lute = equipment("lute", "Lute", """{"categories":["Musical Instruments","Tools"]}""")
    private val rope = equipment("rope", "Rope", """{"categories":["Adventuring Gear"]}""")
    private val bag = magic("bag-of-holding", "Bag of Holding", """{"category":"Wondrous Items","rarity":"Uncommon"}""")
    private val weapon = magic("weapon-1-2-or-3", "Weapon, +1, +2, or +3", """{"category":"Weapons","rarity":"Uncommon (+1), Rare (+2), or Very Rare (+3)"}""")
    private val potion = magic("potion-of-healing", "Potion of Healing", """{"category":"Potions","rarity":"Common"}""")
    private val ring = magic("ring-of-x", "Ring of Something", """{"category":"Rings","rarity":"Rarity Varies"}""")
    private val items = listOf(potion, rope, weapon, longsword, bag, shield, lute, arrows, ring)

    @Test
    fun itemTypesComeFromCategories() {
        assertEquals("Weapons", SrdItemBrowse.type(longsword))
        assertEquals("Armour", SrdItemBrowse.type(shield))
        assertEquals("Ammunition", SrdItemBrowse.type(arrows))
        assertEquals("Tools", SrdItemBrowse.type(lute))
        assertEquals("Adventuring gear", SrdItemBrowse.type(rope))
        assertEquals("Wondrous items", SrdItemBrowse.type(bag))
        assertEquals("Weapons", SrdItemBrowse.type(weapon))
        assertEquals("Potions", SrdItemBrowse.type(potion))
    }

    @Test
    fun typeChipsFollowTheKindInAFixedOrder() {
        assertEquals(listOf("Weapons", "Armour", "Ammunition", "Tools", "Adventuring gear", "Wondrous items", "Rings", "Potions"), SrdItemBrowse.types(items, null))
        assertEquals(listOf("Weapons", "Armour", "Ammunition", "Tools", "Adventuring gear"), SrdItemBrowse.types(items, SrdItemKind.Equipment))
        assertEquals(listOf("Weapons", "Wondrous items", "Rings", "Potions"), SrdItemBrowse.types(items, SrdItemKind.MagicItem))
    }

    @Test
    fun aRarityRangeCountsAsEveryRarityInIt() {
        assertEquals(setOf(ItemRarity.Uncommon, ItemRarity.Rare, ItemRarity.VeryRare), SrdItemBrowse.rarities(weapon))
        assertEquals(setOf(ItemRarity.Common), SrdItemBrowse.rarities(potion))
        assertTrue(SrdItemBrowse.rarities(ring).isEmpty())
        assertTrue(SrdItemBrowse.rarities(longsword).isEmpty())
    }

    @Test
    fun noFiltersListsEverythingByName() {
        assertEquals(
            listOf("Arrows", "Bag of Holding", "Longsword", "Lute", "Potion of Healing", "Ring of Something", "Rope", "Shield", "Weapon, +1, +2, or +3"),
            SrdItemBrowse.filter(items, "", null, null, null).map { it.name },
        )
    }

    @Test
    fun itemFiltersCombine() {
        assertEquals(listOf("Longsword", "Weapon, +1, +2, or +3"), SrdItemBrowse.filter(items, "", null, "Weapons", null).map { it.name })
        assertEquals(listOf("Longsword"), SrdItemBrowse.filter(items, "", SrdItemKind.Equipment, "Weapons", null).map { it.name })
        assertEquals(listOf("Weapon, +1, +2, or +3"), SrdItemBrowse.filter(items, "", null, "Weapons", ItemRarity.Rare).map { it.name })
        assertEquals(listOf("Bag of Holding", "Weapon, +1, +2, or +3"), SrdItemBrowse.filter(items, "", null, null, ItemRarity.Uncommon).map { it.name })
        assertEquals(listOf("Potion of Healing"), SrdItemBrowse.filter(items, "  heal ", null, null, null).map { it.name })
        assertTrue(SrdItemBrowse.filter(items, "", SrdItemKind.Equipment, null, ItemRarity.Common).isEmpty())
    }

    // Types, sizes and CRs as seeded.
    private val rat = monster("rat", "Rat", """{"type":"beast","size":"Tiny","cr":"0"}""")
    private val goblin = monster("goblin-warrior", "Goblin Warrior", """{"type":"fey","size":"Small","cr":"1/4"}""")
    private val bandit = monster("bandit", "Bandit", """{"type":"humanoid","size":"Medium or small","cr":"1/8"}""")
    private val ogre = monster("ogre", "Ogre", """{"type":"giant","size":"Large","cr":"2"}""")
    private val swarm = monster("swarm-of-rats", "Swarm of Rats", """{"type":"swarm of tiny beasts","size":"Medium","cr":"1/4"}""")
    private val troll = monster("troll", "Troll", """{"type":"giant","size":"Large","cr":"5"}""")
    private val dragon = monster("adult-red-dragon", "Adult Red Dragon", """{"type":"dragon","size":"Huge","cr":"17"}""")
    private val monsters = listOf(troll, dragon, ogre, rat, swarm, goblin, bandit)

    @Test
    fun crValuesReadFractions() {
        assertEquals(0.25, SrdMonsterBrowse.crValue("1/4")!!, 0.0)
        assertEquals(0.125, SrdMonsterBrowse.crValue("1/8")!!, 0.0)
        assertEquals(17.0, SrdMonsterBrowse.crValue("17")!!, 0.0)
        assertNull(SrdMonsterBrowse.crValue(""))
        assertNull(SrdMonsterBrowse.crValue("1/0"))
    }

    @Test
    fun crBandsCoverEveryCr() {
        assertTrue(CrBand.UpTo1.contains(0.0)); assertTrue(CrBand.UpTo1.contains(0.5)); assertTrue(CrBand.UpTo1.contains(1.0))
        assertTrue(CrBand.Low.contains(2.0)); assertFalse(CrBand.Low.contains(5.0))
        assertTrue(CrBand.Top.contains(30.0))
    }

    @Test
    fun monsterTypesAndSizes() {
        assertEquals("Swarm", SrdMonsterBrowse.type(swarm))
        assertEquals("Fey", SrdMonsterBrowse.type(goblin))
        assertEquals(listOf("Beast", "Dragon", "Fey", "Giant", "Humanoid", "Swarm"), SrdMonsterBrowse.types(monsters))
        assertEquals(setOf("Medium", "Small"), SrdMonsterBrowse.sizes(bandit))
    }

    @Test
    fun monstersSortByCrThenName() {
        assertEquals(
            listOf("Rat", "Bandit", "Goblin Warrior", "Swarm of Rats", "Ogre", "Troll", "Adult Red Dragon"),
            SrdMonsterBrowse.filter(monsters, "", null, null, null).map { it.name },
        )
    }

    @Test
    fun monsterFiltersCombine() {
        assertEquals(listOf("Rat", "Bandit", "Goblin Warrior", "Swarm of Rats"), SrdMonsterBrowse.filter(monsters, "", CrBand.UpTo1, null, null).map { it.name })
        assertEquals(listOf("Ogre", "Troll"), SrdMonsterBrowse.filter(monsters, "", null, "Giant", null).map { it.name })
        assertEquals(listOf("Troll"), SrdMonsterBrowse.filter(monsters, "", CrBand.Mid, "Giant", "Large").map { it.name })
        assertEquals(listOf("Bandit", "Goblin Warrior"), SrdMonsterBrowse.filter(monsters, "", null, null, "Small").map { it.name })
        assertEquals(listOf("Rat", "Swarm of Rats"), SrdMonsterBrowse.filter(monsters, "rat", null, null, null).map { it.name })
    }

    @Test
    fun quickSearchPutsNamesStartingWithTheQueryFirst() {
        val (found, more) = SrdMonsterBrowse.search(monsters, "rat")
        assertEquals(listOf("Rat", "Swarm of Rats"), found.map { it.name })
        assertFalse(more)
        assertTrue(SrdMonsterBrowse.search(monsters, " ").first.isEmpty())
        assertTrue(SrdMonsterBrowse.search(monsters, "a", limit = 2).second)
    }
}
