package com.tudorEnterprises.bagofholding.objects

import android.content.Context
import com.google.gson.JsonObject
import com.tudorEnterprises.bagofholding.dataModels.ChargeRecovery
import com.tudorEnterprises.bagofholding.dataModels.ItemCategory
import com.tudorEnterprises.bagofholding.dataModels.ItemDetails
import com.tudorEnterprises.bagofholding.dataModels.ItemRarity
import com.tudorEnterprises.bagofholding.dataModels.UseEffect
import com.tudorEnterprises.bagofholding.wizard.DEFAULT_RULES_VERSION
import com.tudorEnterprises.bagofholding.wizard.RulesEntryDto
import com.tudorEnterprises.bagofholding.wizard.arr
import com.tudorEnterprises.bagofholding.wizard.bool
import com.tudorEnterprises.bagofholding.wizard.int
import com.tudorEnterprises.bagofholding.wizard.obj
import com.tudorEnterprises.bagofholding.wizard.str
import com.tudorEnterprises.bagofholding.wizard.strList
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The two reference kinds the item catalogue searches (docs/rules-data.md). */
enum class SrdItemKind(val kind: String, val tag: String) {
    Equipment("equipment", "Equipment"), MagicItem("magic-item", "Magic item")
}

/** One SRD 5.2.1 item: a piece of equipment or a magic item, with its details for filling in the item form. */
data class SrdItem(val kind: SrdItemKind, val key: String, val name: String, val line: String, val data: JsonObject)

/** The SRD item catalogue in the GM's new item form (#137): search it, then start the item from a match. */
object SrdItems {
    /** How many matches are listed at once; typing more narrows them. */
    const val LIMIT = 10

    fun parse(entries: List<RulesEntryDto>?, kind: SrdItemKind): List<SrdItem> = entries.orEmpty()
        .filter { it.kind.isNullOrEmpty() || it.kind == kind.kind }
        .sortedBy { it.sortOrder ?: 0 }
        .mapNotNull { e ->
            val key = e.key?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val name = e.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val data = e.data ?: JsonObject()
            SrdItem(kind, key, name, data.str("line"), data)
        }

    /**
     * Items whose name contains [query] (any case), names starting with it first, then equipment before magic items
     * and alphabetical. Nothing without a query: there are over 400. The flag says there were more than [limit].
     */
    fun search(all: List<SrdItem>, query: String, limit: Int = LIMIT): Pair<List<SrdItem>, Boolean> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList<SrdItem>() to false
        val matches = all.filter { it.name.contains(q, ignoreCase = true) }
            .sortedWith(compareBy({ if (it.name.startsWith(q, ignoreCase = true)) 0 else 1 }, { it.kind.ordinal }, { it.name.lowercase() }))
        return matches.take(limit) to (matches.size > limit)
    }

    private val HEAL = Regex("""regains? (\d+d\d+(?:\s*\+\s*\d+)?) Hit Points""", RegexOption.IGNORE_CASE)
    private val CHARGES = Regex("""has (\d+) charges""", RegexOption.IGNORE_CASE)
    private val BONUS = Regex("""\+([1-3])\b""")
    private val WEAPON_BONUS = Regex("""\+([1-3]) bonus to attack rolls and damage rolls""", RegexOption.IGNORE_CASE)

    /** "2d4 + 2" as the form writes rolls: "2d4+2". */
    private fun roll(text: String) = text.replace(" ", "")

    /** The rarity a magic item's text starts with; null for "Rarity Varies" or anything else. */
    fun rarity(text: String): ItemRarity? {
        val t = text.trim().lowercase()
        return when {
            t.startsWith("very rare") -> ItemRarity.VeryRare
            t.startsWith("uncommon") -> ItemRarity.Uncommon
            t.startsWith("common") -> ItemRarity.Common
            t.startsWith("rare") -> ItemRarity.Rare
            t.startsWith("legendary") -> ItemRarity.Legendary
            t.startsWith("artifact") -> ItemRarity.Artifact
            else -> null
        }
    }

    /**
     * A magic item's description without the lines the SRD starts it with, which repeat its type and rarity
     * ("Wondrous Item", "Uncommon (+1)"): leading short lines that don't end a sentence.
     */
    fun magicRulesText(description: String): String {
        val lines = description.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        val firstSentence = lines.indexOfFirst { it.length >= 80 || it.endsWith('.') || it.endsWith(':') }
        return (if (firstSentence > 0) lines.drop(firstSentence) else lines).joinToString("\n\n")
    }

    /**
     * The item form filled in from [item]. Equipment is made the way the server makes starting equipment (#228):
     * weapons get their damage and properties, armour its AC, packs their contents, ammunition its quantity, and the
     * summary line as the flavour text. A potion that heals ("regains 2d4 + 2 Hit Points") becomes a consumable that
     * heals. A magic item also gets its rarity, attunement, a weapon's +N (from its name, or "+N bonus to attack rolls and
     * damage rolls"), and its charges ("has 7 charges", recharging at dawn when it says so).
     */
    fun toInventoryItem(item: SrdItem, base: InventoryItem = InventoryItem()): InventoryItem {
        val d = item.data
        return when (item.kind) {
            SrdItemKind.Equipment -> {
                val categories = d.strList("categories")
                val description = d.str("description")
                val heal = HEAL.find(description)
                val category = when {
                    "Weapons" in categories -> ItemCategory.Weapon
                    "Armor" in categories -> ItemCategory.Armour
                    heal != null || item.name.startsWith("Potion", ignoreCase = true) -> ItemCategory.Consumable
                    else -> ItemCategory.Gear
                }
                val detail = buildList {
                    if (description.isNotBlank()) add(description.trim())
                    val contents = d.arr("contents").mapNotNull { c ->
                        val o = c as? JsonObject ?: return@mapNotNull null
                        val count = o.int("quantity", 1)
                        val name = o.str("name").ifBlank { o.str("key") }
                        if (count > 1) "$count × $name" else name
                    }
                    if (contents.isNotEmpty()) add("Contains: " + contents.joinToString(", ") + ".")
                }.joinToString("\n\n")
                base.copy(
                    name = item.name, description = item.line.take(255), detail = detail,
                    details = ItemDetails(
                        category = category.value,
                        quantity = d.int("quantity", 1).coerceAtLeast(1),
                        damage = d.str("damage").takeIf { category == ItemCategory.Weapon && it.isNotBlank() },
                        properties = d.strList("properties").joinToString(", ").takeIf { category == ItemCategory.Weapon && it.isNotBlank() },
                        armorClass = d.obj("armorClass")?.int("base", 0)?.takeIf { category == ItemCategory.Armour && it > 0 },
                        useEffect = if (heal != null) UseEffect.Heals.value else UseEffect.None.value,
                        useRoll = heal?.let { roll(it.groupValues[1]) },
                    ),
                )
            }
            SrdItemKind.MagicItem -> {
                val description = d.str("description")
                val heal = HEAL.find(description)
                val category = when (d.str("category")) {
                    "Weapons" -> ItemCategory.Weapon
                    "Armor" -> ItemCategory.Armour
                    "Potions", "Scrolls" -> ItemCategory.Consumable
                    else -> ItemCategory.Wondrous
                }
                val charges = CHARGES.find(description)?.groupValues?.get(1)?.toIntOrNull()
                val by = d.str("attunementBy")
                val rules = magicRulesText(description) + if (by.isNotBlank()) "\n\nRequires attunement by a $by." else ""
                base.copy(
                    name = item.name, description = item.line.take(255), detail = rules.trim(),
                    details = ItemDetails(
                        category = category.value,
                        rarity = rarity(d.str("rarity"))?.value,
                        attunement = d.bool("attunement"),
                        maxCharges = charges,
                        charges = charges,
                        chargeRecovery = if (charges != null && description.contains("at dawn", ignoreCase = true)) ChargeRecovery.Dawn.value else ChargeRecovery.Never.value,
                        useEffect = if (heal != null) UseEffect.Heals.value else UseEffect.None.value,
                        useRoll = heal?.let { roll(it.groupValues[1]) },
                        magicBonus = if (category == ItemCategory.Weapon) (BONUS.find(item.name) ?: WEAPON_BONUS.find(description))?.groupValues?.get(1)?.toIntOrNull() ?: 0 else 0,
                    ),
                )
            }
        }
    }
}

/** The SRD equipment and magic items, downloaded once a run and cached for offline use ([SrdKindCache]). */
object SrdItemRepository {
    private val lock = Mutex()
    private var loaded: List<SrdItem>? = null
    private var checkedOnline = false

    /** Equipment then magic items, or an empty list if they've never been downloaded and the server can't be reached. */
    suspend fun load(context: Context, version: String = DEFAULT_RULES_VERSION): List<SrdItem> = lock.withLock {
        loaded?.takeIf { checkedOnline }?.let { return@withLock it }
        val equipment = SrdKindCache.load(context, SrdItemKind.Equipment.kind, version)
        val magic = SrdKindCache.load(context, SrdItemKind.MagicItem.kind, version)
        checkedOnline = equipment.checkedOnline && magic.checkedOnline
        (SrdItems.parse(equipment.entries, SrdItemKind.Equipment) + SrdItems.parse(magic.entries, SrdItemKind.MagicItem)).also { loaded = it }
    }
}
