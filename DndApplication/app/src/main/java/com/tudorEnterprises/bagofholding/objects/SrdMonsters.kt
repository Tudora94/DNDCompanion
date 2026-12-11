package com.tudorEnterprises.bagofholding.objects

import com.google.gson.JsonObject
import com.tudorEnterprises.bagofholding.dataModels.Monster
import com.tudorEnterprises.bagofholding.dataModels.MonsterAttack
import com.tudorEnterprises.bagofholding.wizard.RulesEntryDto
import com.tudorEnterprises.bagofholding.wizard.arr
import com.tudorEnterprises.bagofholding.wizard.int
import com.tudorEnterprises.bagofholding.wizard.obj
import com.tudorEnterprises.bagofholding.wizard.str
import com.tudorEnterprises.bagofholding.wizard.strList

/** One SRD 5.2.1 monster from the rules (`monster` kind, docs/rules-data.md), with its details for copying. */
data class SrdMonster(val key: String, val name: String, val line: String, val data: JsonObject)

/**
 * What the monster search shows: the monsters the GM made, their copies of SRD monsters, and SRD monsters they
 * haven't copied yet (#134, #266).
 */
data class MonsterSearchResult(val mine: List<Monster>, val srdCopies: List<Monster>, val srd: List<SrdMonster>, val moreSrd: Boolean)

/**
 * The SRD monsters in the monster search (#134): parsing the cached `GetKind/monster` entries, one search over
 * them and the GM's own (homebrew) monsters, and copying a picked one into the GM's library.
 */
object SrdMonsters {
    /** How many SRD matches are listed at once; typing more narrows them. */
    const val SRD_LIMIT = 10

    fun parse(entries: List<RulesEntryDto>?): List<SrdMonster> = entries.orEmpty()
        .filter { it.kind.isNullOrEmpty() || it.kind == "monster" }
        .sortedBy { it.sortOrder ?: 0 }
        .mapNotNull { e ->
            val key = e.key?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val name = e.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val data = e.data ?: JsonObject()
            SrdMonster(key, name, data.str("line"), data)
        }

    /**
     * One search over the GM's [library] and the [srd] monsters. The monsters the GM made come first and are listed
     * even with no [query]. Then the SRD side: their copies of SRD monsters, then SRD monsters they haven't copied
     * (an SRD monster with a copy is listed only as the copy), names starting with the query first, at most [limit]
     * between them. The SRD side needs a query (there are over 300), and [mineOnly] leaves it out altogether: a copy
     * is still an SRD monster.
     */
    fun search(library: List<Monster>, srd: List<SrdMonster>, query: String, mineOnly: Boolean, limit: Int = SRD_LIMIT): MonsterSearchResult {
        val q = query.trim()
        fun Monster.matches() = q.isEmpty() || name.contains(q, ignoreCase = true) || shownName.orEmpty().contains(q, ignoreCase = true)
        val mine = library.filter { it.srdKey.isNullOrBlank() && it.matches() }
        if (mineOnly || q.isEmpty()) return MonsterSearchResult(mine, emptyList(), emptyList(), false)
        val startsFirst = { name: String -> if (name.startsWith(q, ignoreCase = true)) 0 else 1 }
        val copies = library.filter { !it.srdKey.isNullOrBlank() && it.matches() }.sortedBy { startsFirst(it.name) }
        val copied = library.mapNotNull { it.srdKey?.takeIf { k -> k.isNotBlank() } }.toSet()
        val matches = srd.filter { it.name.contains(q, ignoreCase = true) && it.key !in copied }.sortedBy { startsFirst(it.name) }
        val shownCopies = copies.take(limit)
        return MonsterSearchResult(mine, shownCopies, matches.take(limit - shownCopies.size), copies.size + matches.size > limit)
    }

    /**
     * The library copy of an SRD monster: its HP, AC, initiative bonus, CR, the actions that roll damage as
     * attacks, and the rest of its stat block (abilities, resistances, senses, traits and actions) as text, within
     * the limits SaveMonster checks.
     */
    fun toLibraryMonster(m: SrdMonster): Monster {
        val d = m.data
        return Monster(
            name = m.name.trim().take(90),
            srdKey = m.key,
            hp = d.int("hp", 1).coerceIn(1, 9999),
            hpDice = d.str("hpDice").trim().take(30).ifEmpty { null },
            armorClass = d.int("ac", 10).coerceIn(0, 50),
            initiativeBonus = d.int("initiativeBonus", modifier(d.obj("abilities")?.int("dex", 10) ?: 10)).coerceIn(-10, 20),
            cr = d.str("cr").trim().take(10).ifEmpty { null },
            abilities = statBlockText(d),
            attacks = attacks(d),
        )
    }

    /** Actions that roll damage, attack rolls first: the first damage dice, so Roll works (the rest is in the text). */
    internal fun attacks(d: JsonObject): List<MonsterAttack> =
        listOf("actions", "bonusActions", "reactions", "legendaryActions").flatMap { list -> d.arr(list).mapNotNull { it as? JsonObject } }
            .mapNotNull { a ->
                val damage = a.strList("damage").firstOrNull()?.trim().orEmpty()
                val toHit = a.get("attackBonus")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asInt
                if (damage.isEmpty() && toHit == null) return@mapNotNull null
                MonsterAttack(a.str("name").trim().ifEmpty { "Attack" }.take(90), toHit?.coerceIn(-10, 30), damage.take(50))
            }
            .sortedBy { if (it.toHit != null) 0 else 1 }
            .take(12)

    /** The stat block as plain text, for the tracker: everything a GM looks up mid-fight. */
    internal fun statBlockText(d: JsonObject): String {
        val lines = mutableListOf<String>()
        listOf(listOf(d.str("size"), d.str("type")).filter { it.isNotBlank() }.joinToString(" "), d.str("alignment"))
            .filter { it.isNotBlank() }.joinToString(", ").capitalised().takeIf { it.isNotEmpty() }?.let { lines += it }
        d.str("cr").takeIf { it.isNotBlank() }?.let { cr -> lines += "CR $cr" + (d.int("xp", 0).takeIf { it > 0 }?.let { " ($it XP)" } ?: "") }
        d.str("speed").takeIf { it.isNotBlank() }?.let { lines += "Speed $it" }
        d.obj("abilities")?.let { a ->
            lines += listOf("str", "dex", "con", "int", "wis", "cha").joinToString(" · ") { k ->
                val score = a.int(k, 10)
                "${k.uppercase()} $score (${signed(modifier(score))})"
            }
        }
        d.obj("saves")?.let { s -> s.entrySet().joinToString(", ") { (k, v) -> "${k.uppercase()} ${signed(v.asIntOr(0))}" }.takeIf { it.isNotEmpty() }?.let { lines += "Saves $it" } }
        d.obj("skills")?.let { s -> s.entrySet().joinToString(", ") { (k, v) -> "$k ${signed(v.asIntOr(0))}" }.takeIf { it.isNotEmpty() }?.let { lines += "Skills $it" } }
        listOf("vulnerabilities" to "Vulnerabilities", "resistances" to "Resistances", "immunities" to "Immunities", "conditionImmunities" to "Condition immunities")
            .forEach { (k, label) -> d.strList(k).takeIf { it.isNotEmpty() }?.let { lines += "$label ${it.joinToString(", ")}" } }
        val senses = listOf(d.str("senses"), d.int("passivePerception", 0).takeIf { it > 0 }?.let { "Passive Perception $it" }.orEmpty()).filter { it.isNotBlank() }
        if (senses.isNotEmpty()) lines += "Senses " + senses.joinToString("; ")
        d.str("languages").takeIf { it.isNotBlank() }?.let { lines += "Languages $it" }
        listOf("traits" to "Traits", "actions" to "Actions", "bonusActions" to "Bonus actions", "reactions" to "Reactions", "legendaryActions" to "Legendary actions")
            .forEach { (k, label) ->
                val entries = d.arr(k).mapNotNull { it as? JsonObject }
                if (entries.isEmpty()) return@forEach
                lines += ""
                lines += label.uppercase()
                entries.forEach { e ->
                    val usage = e.str("usage").takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                    lines += "${e.str("name")}$usage. ${e.str("desc")}".trim()
                }
            }
        return lines.joinToString("\n").replace("**", "").trim()
    }

    fun modifier(score: Int): Int = Math.floorDiv(score - 10, 2)

    private fun signed(n: Int) = if (n >= 0) "+$n" else "−${-n}"

    private fun String.capitalised() = replaceFirstChar { it.uppercase() }

    private fun com.google.gson.JsonElement.asIntOr(default: Int): Int =
        takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asInt ?: default
}
