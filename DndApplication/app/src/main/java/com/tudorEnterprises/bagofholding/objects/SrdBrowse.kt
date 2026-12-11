package com.tudorEnterprises.bagofholding.objects

import com.tudorEnterprises.bagofholding.dataModels.ItemRarity
import com.tudorEnterprises.bagofholding.wizard.str
import com.tudorEnterprises.bagofholding.wizard.strList

/**
 * "Browse the SRD" for the new item form (#279): every SRD item, narrowed by kind, type, rarity and a name filter, for
 * when the GM wants ideas rather than a particular item.
 */
object SrdItemBrowse {
    /** The types in the order the chips show them; only the ones with items are shown. */
    val TYPE_ORDER = listOf(
        "Weapons", "Armour", "Ammunition", "Tools", "Adventuring gear",
        "Wondrous items", "Rings", "Potions", "Scrolls", "Wands", "Staffs", "Rods",
    )

    private val MAGIC_TYPES = mapOf(
        "Wondrous Items" to "Wondrous items", "Weapons" to "Weapons", "Armor" to "Armour", "Rings" to "Rings",
        "Potions" to "Potions", "Scrolls" to "Scrolls", "Wands" to "Wands", "Staffs" to "Staffs", "Rods" to "Rods",
    )

    /** What kind of thing [item] is, as a chip says it: equipment by its categories, a magic item by its category. */
    fun type(item: SrdItem): String = when (item.kind) {
        SrdItemKind.Equipment -> {
            val c = item.data.strList("categories")
            when {
                "Weapons" in c -> "Weapons"
                "Armor" in c -> "Armour"
                "Ammunition" in c -> "Ammunition"
                "Tools" in c -> "Tools"
                else -> "Adventuring gear"
            }
        }
        SrdItemKind.MagicItem -> item.data.str("category").let { MAGIC_TYPES[it] ?: it.ifBlank { "Wondrous items" } }
    }

    /** The types the [all] items of [kind] (or of both, when null) have, in [TYPE_ORDER], then any others by name. */
    fun types(all: List<SrdItem>, kind: SrdItemKind?): List<String> {
        val present = all.filter { kind == null || it.kind == kind }.map(::type).toSet()
        return TYPE_ORDER.filter { it in present } + (present - TYPE_ORDER.toSet()).sorted()
    }

    /**
     * Every rarity a magic item can be: "Uncommon (+1), Rare (+2), or Very Rare (+3)" is all three. Empty for
     * equipment and for "Rarity Varies".
     */
    fun rarities(item: SrdItem): Set<ItemRarity> {
        if (item.kind != SrdItemKind.MagicItem) return emptySet()
        return item.data.str("rarity").split(',', ';').flatMap { it.split(" or ") }
            .mapNotNull { SrdItems.rarity(it.trim().removePrefix("or ").trim()) }.toSet()
    }

    /**
     * The items matching every filter that is set: [kind], [type], [rarity] (magic items only, so it leaves equipment
     * out) and a [query] in the name, sorted by name. Unlike the quick search, an empty query lists them all.
     */
    fun filter(all: List<SrdItem>, query: String, kind: SrdItemKind?, type: String?, rarity: ItemRarity?): List<SrdItem> {
        val q = query.trim()
        return all.filter { item ->
            (kind == null || item.kind == kind) &&
                (type == null || type(item) == type) &&
                (rarity == null || rarity in rarities(item)) &&
                (q.isEmpty() || item.name.contains(q, ignoreCase = true))
        }.sortedWith(compareBy({ it.name.lowercase() }, { it.kind.ordinal }))
    }
}

/** A challenge rating band for the monster browser's chips. */
enum class CrBand(val label: String, val min: Double, val max: Double) {
    UpTo1("CR 0–1", 0.0, 1.0), Low("CR 2–4", 2.0, 4.0), Mid("CR 5–10", 5.0, 10.0), High("CR 11–16", 11.0, 16.0), Top("CR 17+", 17.0, Double.MAX_VALUE);

    fun contains(cr: Double) = cr in min..max
}

/** "Browse the SRD" for the GM's new monster form (#279): the SRD monsters by CR, type, size and a name filter. */
object SrdMonsterBrowse {
    /** Sizes from smallest, as the chips show them. */
    val SIZES = listOf("Tiny", "Small", "Medium", "Large", "Huge", "Gargantuan")

    /** "1/4" as 0.25, "5" as 5; null when it isn't a CR. */
    fun crValue(cr: String): Double? {
        val t = cr.trim()
        val parts = t.split('/')
        return if (parts.size == 2) {
            val n = parts[0].trim().toDoubleOrNull(); val d = parts[1].trim().toDoubleOrNull()
            if (n != null && d != null && d != 0.0) n / d else null
        } else t.toDoubleOrNull()
    }

    fun cr(m: SrdMonster): Double? = crValue(m.data.str("cr"))

    /** The monster's type as a chip says it: "Beast", and every swarm ("swarm of tiny beasts") as "Swarm". */
    fun type(m: SrdMonster): String {
        val t = m.data.str("type").trim().lowercase()
        return when {
            t.isEmpty() -> "Other"
            t.startsWith("swarm") -> "Swarm"
            else -> t.substringBefore(' ').replaceFirstChar { it.uppercase() }
        }
    }

    /** The types the monsters have, by name. */
    fun types(all: List<SrdMonster>): List<String> = all.map(::type).toSet().sorted()

    /** Every size the monster can be: "Medium or small" is both. */
    fun sizes(m: SrdMonster): Set<String> = m.data.str("size").split(" or ", ",")
        .map { it.trim().lowercase() }.mapNotNull { s -> SIZES.firstOrNull { it.lowercase() == s } }.toSet()

    /**
     * The monsters matching every filter that is set: [band], [type], [size] and a [query] in the name, lowest CR
     * first, then by name. An empty query lists them all.
     */
    fun filter(all: List<SrdMonster>, query: String, band: CrBand?, type: String?, size: String?): List<SrdMonster> {
        val q = query.trim()
        return all.filter { m ->
            (band == null || cr(m)?.let(band::contains) == true) &&
                (type == null || type(m) == type) &&
                (size == null || size in sizes(m)) &&
                (q.isEmpty() || m.name.contains(q, ignoreCase = true))
        }.sortedWith(compareBy({ cr(it) ?: Double.MAX_VALUE }, { it.name.lowercase() }))
    }

    /** The quick "Search the SRD" in the new monster form: names containing [query], starting with it first. */
    fun search(all: List<SrdMonster>, query: String, limit: Int = SrdMonsters.SRD_LIMIT): Pair<List<SrdMonster>, Boolean> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList<SrdMonster>() to false
        val matches = all.filter { it.name.contains(q, ignoreCase = true) }
            .sortedWith(compareBy({ if (it.name.startsWith(q, ignoreCase = true)) 0 else 1 }, { it.name.lowercase() }))
        return matches.take(limit) to (matches.size > limit)
    }
}
