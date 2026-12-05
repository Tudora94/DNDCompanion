package com.tudorEnterprises.bagofholding.objects

import com.tudorEnterprises.bagofholding.constants.ItemType
import com.tudorEnterprises.bagofholding.dataModels.CombatantState
import com.tudorEnterprises.bagofholding.dataModels.EncounterState
import com.tudorEnterprises.bagofholding.dataModels.requests.NewMonster

/** Small rules used by the live session screens, kept here so they can be unit tested. */
object LiveSessionLogic {
    /** Share of max HP remaining, 0..1. A character with no max HP set shows as full. */
    fun hpFraction(current: Int, max: Int): Float = if (max <= 0) 1f else (current.toFloat() / max).coerceIn(0f, 1f)

    enum class HpBand { HEALTHY, HURT, CRITICAL }

    /** Above half: healthy; above a quarter: hurt; otherwise critical. */
    fun hpBand(current: Int, max: Int): HpBand {
        val f = hpFraction(current, max)
        return when {
            f > 0.5f -> HpBand.HEALTHY
            f > 0.25f -> HpBand.HURT
            else -> HpBand.CRITICAL
        }
    }

    /** "HP 12/20 (+3)" */
    fun hpText(current: Int, max: Int, temp: Int): String = "HP $current/$max" + if (temp > 0) " (+$temp)" else ""

    /** A typed damage/heal amount: a whole number from 1 to 9999, otherwise null. */
    fun parseAmount(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in 1..9999 }

    /** What the DM sees on a loot item, e.g. "Quest item · 1 secret section". Players never see the secret part. */
    fun lootLabel(itemType: Int, secretSections: Int): String {
        val type = ItemType.fromValue(itemType).label
        return when {
            secretSections <= 0 -> type
            secretSections == 1 -> "$type · 1 secret section"
            else -> "$type · $secretSections secret sections"
        }
    }

    /**
     * Who acts after the current combatant: the next one in order, wrapping round, skipping defeated monsters
     * (the server skips them too). Null if there's no fight or nobody else can act.
     */
    fun nextUp(encounter: EncounterState?): CombatantState? {
        val order = encounter?.combatants.orEmpty()
        if (encounter == null || !encounter.isFighting || order.isEmpty()) return null
        val start = order.indexOfFirst { it.id == encounter.currentCombatantId }.coerceAtLeast(0)
        for (step in 1..order.size) {
            val candidate = order[(start + step) % order.size]
            val defeated = candidate.isMonster && candidate.hpStatus == "Down"
            if (!defeated) return if (candidate.id == encounter.currentCombatantId) null else candidate
        }
        return null
    }

    /** For "d20 + 2": "+ 2", "+ 0", "- 1" */
    fun signed(n: Int): String = if (n >= 0) "+ $n" else "- ${-n}"

    /** The combat log's round tag: "R2", "Setup" while rolling initiative, or "" outside combat. */
    fun roundTag(round: Int?): String = when {
        round == null -> ""
        round == 0 -> "Setup"
        else -> "R$round"
    }

    /** Characters still to enter initiative while it's being rolled. */
    fun waitingForInitiative(encounter: EncounterState?): Int =
        if (encounter?.isRolling == true) encounter.combatants.orEmpty().count { !it.isMonster && it.initiative == null } else 0

    /** A monster row in the add-monsters form, as typed. */
    data class MonsterDraft(
        val name: String = "",
        val hp: String = "",
        val ac: String = "",
        val bonus: String = "0",
        val count: String = "1",
        /** "Players see it as": optional cover name. */
        val shownName: String = "",
        /** Also add it to the GM's monster library when the encounter is saved. */
        val saveForReuse: Boolean = false,
    )

    /** Turns a typed monster row into a request, or says what's wrong with it. Same limits as the server. */
    fun parseMonster(d: MonsterDraft): Pair<NewMonster?, String?> {
        val name = d.name.trim()
        val hp = d.hp.trim().toIntOrNull()
        val ac = d.ac.trim().ifEmpty { "10" }.toIntOrNull()
        val bonus = d.bonus.trim().ifEmpty { "0" }.removePrefix("+").toIntOrNull()
        val count = d.count.trim().ifEmpty { "1" }.toIntOrNull()
        return when {
            name.isEmpty() || name.length > 90 -> null to "Give each monster a name"
            hp == null || hp !in 1..9999 -> null to "$name needs HP between 1 and 9999"
            ac == null || ac !in 0..50 -> null to "$name needs an AC between 0 and 50"
            bonus == null || bonus !in -10..20 -> null to "$name's initiative bonus must be between -10 and +20"
            count == null || count !in 1..20 -> null to "Add between 1 and 20 of $name"
            d.shownName.trim().length > 90 -> null to "The name players see for $name can be up to 90 characters"
            else -> NewMonster(name, hp, ac, bonus, count, shownName = d.shownName.trim().ifEmpty { null }) to null
        }
    }

    /** For the DM, an item a character holds: "Quest item · 1 secret still hidden", or just the type when none are. */
    fun heldItemLabel(itemType: Int, hiddenSections: Int): String {
        val type = ItemType.fromValue(itemType).label
        return when {
            hiddenSections <= 0 -> type
            hiddenSections == 1 -> "$type · 1 secret still hidden"
            else -> "$type · $hiddenSections secrets still hidden"
        }
    }

    /** "2× Skeleton, Drowned Priest", or "No monsters" */
    fun monsterSummary(monsters: List<NewMonster>?): String =
        monsters.orEmpty().joinToString(", ") { if (it.count > 1) "${it.count}× ${it.name}" else it.name }.ifEmpty { "No monsters" }

    /** A saved monster back into an editable form row. */
    fun toDraft(m: NewMonster): MonsterDraft =
        MonsterDraft(m.name, m.hp.toString(), m.armorClass.toString(), m.initiativeBonus.toString(), m.count.toString(), m.shownName.orEmpty())

    /** A prepared encounter's monsters split into NPCs and library monsters (picked) and custom ones (typed). */
    fun isLinked(m: NewMonster): Boolean = m.npcId != null || m.monsterId != null

    /** The list summary, using the name players see when there's a cover name: "2× Ash wight (seen as Ash-covered corpse)". */
    fun monsterLine(m: NewMonster): String =
        (if (m.count > 1) "${m.count}× " else "") + m.name + (m.shownName?.takeIf { it.isNotBlank() }?.let { " (seen as $it)" } ?: "")

    /**
     * Adds a library monster or NPC to a picked list. A library monster already there goes up by one (to 20);
     * an NPC can only be in once.
     */
    fun addPicked(picked: List<NewMonster>, m: NewMonster): List<NewMonster> = when {
        m.npcId != null -> if (picked.any { it.npcId == m.npcId }) picked else picked + m.copy(count = 1)
        m.monsterId != null && picked.any { it.monsterId == m.monsterId } ->
            picked.map { if (it.monsterId == m.monsterId) it.copy(count = (it.count + 1).coerceAtMost(20)) else it }
        else -> picked + m
    }

    /** Changes a picked library monster's count by [delta]; at 0 it's removed. NPCs are only removed. */
    fun changeCount(picked: List<NewMonster>, index: Int, delta: Int): List<NewMonster> {
        val m = picked.getOrNull(index) ?: return picked
        val n = if (m.npcId != null) (if (delta < 0) 0 else 1) else (m.count + delta).coerceAtMost(20)
        return if (n <= 0) picked.filterIndexed { i, _ -> i != index } else picked.mapIndexed { i, x -> if (i == index) x.copy(count = n) else x }
    }
}
