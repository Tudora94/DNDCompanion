package com.tudorEnterprises.bagofholding.objects

import com.tudorEnterprises.bagofholding.constants.ItemType
import com.tudorEnterprises.bagofholding.dataModels.CombatantState
import com.tudorEnterprises.bagofholding.dataModels.EncounterState
import com.tudorEnterprises.bagofholding.dataModels.CombatAttack
import com.tudorEnterprises.bagofholding.dataModels.RollResultState
import com.tudorEnterprises.bagofholding.dataModels.SessionItem
import kotlin.random.Random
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
            if (!candidate.isOut) return if (candidate.id == encounter.currentCombatantId) null else candidate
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

    /** An encounter card's loot line, e.g. "Loot: 120 gp, Amulet of Whispers"; null if there's none. */
    fun encounterLootLine(e: com.tudorEnterprises.bagofholding.dataModels.PreparedEncounter): String? {
        val parts = listOfNotNull(e.lootGold.takeIf { it > 0 }?.let { "$it gp" }) + e.loot.orEmpty().map { it.name }
        return if (parts.isEmpty()) null else "Loot: " + parts.joinToString(", ")
    }

    /** Where a fight's waiting gold came from, for the Loot tab: "150 gp from Goblin ambush". */
    fun encounterGoldLine(g: com.tudorEnterprises.bagofholding.dataModels.EncounterGold): String =
        "${g.gold} gp from " + g.name.ifBlank { "the last fight" }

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

    // ---------- dice ----------

    /** "2d6+3" as numbers. [count] 0 means a flat number such as "5". */
    data class Dice(val count: Int, val sides: Int, val modifier: Int) {
        override fun toString(): String =
            (if (count > 0) "${count}d$sides" else "") + when {
                count == 0 -> "$modifier"
                modifier > 0 -> " + $modifier"
                modifier < 0 -> " - ${-modifier}"
                else -> ""
            }
    }

    private val diceRegex = Regex("""^\s*(?:(\d{0,2})\s*d\s*(\d{1,3}))?\s*(?:([+-])\s*(\d{1,4}))?\s*$""", RegexOption.IGNORE_CASE)

    /** Reads "2d6+3", "d20", "1d8 - 1" or a flat "5" (the dice part of "2d6+3 slashing" too). Null if it isn't dice. */
    fun parseDice(text: String?): Dice? {
        val head = text.orEmpty().trim().takeWhile { it.isDigit() || it in "dD+- " }.trim()
        if (head.isEmpty()) return null
        head.toIntOrNull()?.let { return if (it in 0..9999) Dice(0, 0, it) else null }
        val m = diceRegex.matchEntire(head) ?: return null
        val sides = m.groupValues[2].toIntOrNull() ?: return null
        val count = m.groupValues[1].ifEmpty { "1" }.toInt()
        if (count !in 1..50 || sides !in 2..100) return null
        val mod = m.groupValues[4].toIntOrNull()?.let { if (m.groupValues[3] == "-") -it else it } ?: 0
        return Dice(count, sides, mod)
    }

    /** Rolls [dice]; with [doubleDice] (a critical hit) the dice are rolled twice as many times. Never below 0. */
    fun roll(dice: Dice, random: Random = Random, doubleDice: Boolean = false): Int {
        val n = if (doubleDice) dice.count * 2 else dice.count
        return ((1..n).sumOf { random.nextInt(1, dice.sides + 1) } + dice.modifier).coerceAtLeast(0)
    }

    /** The words after the dice: "2d6+3 slashing" -> "slashing". */
    fun damageType(damage: String?): String = damage.orEmpty().trim().dropWhile { it.isDigit() || it in "dD+- " }.trim()

    /** A rolled attack, for the GM's stat block. */
    data class AttackRoll(val name: String, val d20: Int, val toHit: Int?, val damage: Int?, val damageType: String) {
        val isCrit get() = d20 == 20
        val isFumble get() = d20 == 1
        /** "Scimitar · d20 rolled 14" */
        val title get() = "$name · d20 rolled $d20"
        /** "Critical hit!", "Natural 1, misses" or "18 to hit" */
        val hitText get() = when {
            isCrit -> "Critical hit!"
            isFumble -> "Natural 1, misses"
            toHit != null -> "${d20 + toHit} to hit"
            else -> "d20 $d20"
        }
        /** "9 slashing (dice doubled)", or "" when the damage isn't dice the app can roll. */
        val damageText get() = if (damage == null) "" else listOf("$damage", damageType).filter { it.isNotBlank() }.joinToString(" ") + if (isCrit) " (dice doubled)" else ""
    }

    /** Rolls a d20 for [attack] and its damage; a 20 doubles the damage dice. */
    fun rollAttack(attack: CombatAttack, random: Random = Random): AttackRoll {
        val d20 = random.nextInt(1, 21)
        val dice = parseDice(attack.damage)
        val dmg = dice?.let { roll(it, random, doubleDice = d20 == 20 && it.count > 0) }
        return AttackRoll(attack.name, d20, attack.toHit, dmg, damageType(attack.damage))
    }

    /** "Scimitar +4 · 1d6+2 slashing" */
    fun attackLine(a: CombatAttack): String =
        a.name + (a.toHit?.let { " " + (if (it >= 0) "+$it" else "$it") } ?: "") + a.damage.orEmpty().takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()

    // ---------- conditions ----------

    /** "Until removed", "1 round", "3 rounds" */
    fun roundsLabel(rounds: Int): String = when (rounds) {
        0 -> "Until removed"
        1 -> "1 round"
        else -> "$rounds rounds"
    }

    /** Conditions with the rounds left on timed ones: "Poisoned (2) · Prone". */
    fun conditionsText(conditions: List<String>?, rounds: Map<String, Int>?): String =
        conditions.orEmpty().joinToString(" · ") { c ->
            val left = rounds.orEmpty().entries.firstOrNull { it.key.equals(c, ignoreCase = true) }?.value
            if (left != null && left > 0) "$c ($left)" else c
        }

    // ---------- NPCs at 0 HP ----------

    enum class Fate(val value: Int, val label: String, val note: String) {
        Dead(1, "Dead", "Marked dead in your NPCs and the party's journal"),
        KnockedOut(2, "Knocked out", "Stays alive at 0 HP. The party can question them"),
        Fled(3, "Fled", "Gets away on 1 HP. Their HP carries over to next time");

        companion object {
            fun fromValue(value: Int?): Fate? = entries.firstOrNull { it.value == value }
        }
    }

    /** True when the GM should be asked what happened to an NPC: at 0 HP and not decided yet. */
    fun needsFate(c: CombatantState): Boolean = c.isMonster && c.npcId != null && c.fate == null && c.maxHp > 0 && c.hp <= 0

    // ---------- death saves ----------

    /** Where a character at 0 HP stands. */
    enum class DownState { DYING, STABLE, DEAD }

    fun downState(successes: Int, failures: Int): DownState = when {
        failures >= 3 -> DownState.DEAD
        successes >= 3 -> DownState.STABLE
        else -> DownState.DYING
    }

    /** What a death save roll means, the same rules as the server. */
    fun deathSaveText(roll: Int): String = when {
        roll == 20 -> "You rolled a 20: you're back up with 1 HP."
        roll == 1 -> "You rolled a 1: two failures."
        roll >= 10 -> "You rolled $roll: a success."
        else -> "You rolled $roll: a failure."
    }

    /** "Successes 1 of 3 · failures 2 of 3" */
    /** "Hit Dice 2 of 5 left · d8" (#135). */
    fun hitDiceLine(a: com.tudorEnterprises.bagofholding.dataModels.Attendee): String {
        val left = (a.level - a.hitDiceSpent).coerceIn(0, a.level)
        return "Hit Dice $left of ${a.level} left · d${a.hitDie}"
    }

    fun savesText(successes: Int, failures: Int): String = "Successes $successes of 3 · failures $failures of 3"

    // ---------- roll requests ----------

    val ABILITIES = listOf("STR" to "Strength", "DEX" to "Dexterity", "CON" to "Constitution", "INT" to "Intelligence", "WIS" to "Wisdom", "CHA" to "Charisma")

    fun abilityName(code: String): String = ABILITIES.firstOrNull { it.first.equals(code, ignoreCase = true) }?.second ?: code

    /** "Wisdom saving throw", "Strength check" */
    fun rollName(kind: Int, ability: String): String = abilityName(ability) + if (kind == 2) " saving throw" else " check"

    /** For the GM: "Pass", "Fail" or "Rolling…". */
    fun rollVerdict(r: RollResultState): String = when {
        r.total == null -> "Rolling…"
        r.passed == true -> "Pass"
        else -> "Fail"
    }

    /** "2 of 4 in" */
    fun rollProgress(results: List<RollResultState>?): String {
        val all = results.orEmpty()
        return "${all.count { it.total != null }} of ${all.size} in"
    }

    // ---------- items ----------

    /** Whether a player can Use the item at the table: something with charges left, or a consumable they have. */
    fun canUse(item: SessionItem): Boolean = when {
        item.charges != null -> item.charges > 0
        item.category == 4 -> item.quantity > 0
        else -> false
    }

    /** "×2", "3/7 charges" or "" */
    fun itemBadge(item: SessionItem): String = when {
        item.charges != null && item.maxCharges != null -> "${item.charges}/${item.maxCharges} charges"
        item.charges != null -> "${item.charges} charges"
        item.quantity > 1 -> "×${item.quantity}"
        else -> ""
    }

    /** What Use says before rolling: "Heals 2d4 + 2. It's used up afterwards, and the GM sees it in the session log." */
    fun useNote(item: SessionItem): String {
        val dice = parseDice(item.useRoll)
        val spends = if (item.charges != null) "It uses a charge" else "It's used up afterwards"
        val what = when {
            item.useEffect == 1 && dice != null -> "Heals $dice. "
            item.useEffect == 1 -> "Heals you. "
            else -> ""
        }
        return "$what$spends, and the GM sees it in the session log."
    }

    // ---------- coins ----------

    /** Who gets what when [gold] is shared: the same split as the server. Names in order; the party fund last. */
    fun coinSplit(gold: Int, names: List<String>, toPartyFund: Boolean): List<Pair<String, Int>> {
        if (gold <= 0 || (names.isEmpty() && !toPartyFund)) return emptyList()
        if (names.isEmpty()) return listOf("Party fund" to gold)
        val each = gold / names.size
        val left = gold - each * names.size
        val people = names.mapIndexed { i, n -> n to each + if (!toPartyFund && i == 0) left else 0 }
        return if (toPartyFund && left > 0) people + ("Party fund" to left) else people
    }

    /** "85 gp each, 2 gp to the party fund", "All of it goes to Wren", "All of it goes to the party fund" */
    fun coinSplitText(gold: Int, names: List<String>, toPartyFund: Boolean): String {
        if (gold <= 0) return "Type how many gold pieces"
        if (names.isEmpty()) return if (toPartyFund) "All of it goes to the party fund" else "Choose who gets it"
        if (names.size == 1 && !toPartyFund) return "All of it goes to ${names[0]}"
        val each = gold / names.size
        val left = gold - each * names.size
        return "$each gp each" + when {
            left == 0 -> ""
            toPartyFund -> ", $left gp to the party fund"
            else -> ", $left gp extra to ${names[0]}"
        }
    }

    // ---------- notices ----------

    /** The small label over a player's pop-up. */
    fun noticeLabel(kind: Int): String = when (kind) {
        1 -> "Item received"
        2 -> "Secret revealed"
        3 -> "Someone new"
        4 -> "Coins"
        else -> "From the GM"
    }

    // ---------- NPCs ----------

    /** NPCs whose name, the name players know them by, role or place contains [query]. */
    fun searchNpcs(npcs: List<com.tudorEnterprises.bagofholding.dataModels.Npc>, query: String): List<com.tudorEnterprises.bagofholding.dataModels.Npc> {
        val q = query.trim()
        if (q.isEmpty()) return npcs
        return npcs.filter { n -> listOf(n.name, n.shownName, n.role, n.location).any { it.orEmpty().contains(q, ignoreCase = true) } }
    }

    // ---------- GM table and combat layout ----------

    /** How long the session has run, as the GM's header shows it: "0:42", "2:05". Empty before it has a start time. */
    fun clockText(startMs: Long, nowMs: Long): String {
        if (startMs <= 0) return ""
        val minutes = ((nowMs - startMs).coerceAtLeast(0)) / 60_000
        return "${minutes / 60}:" + (minutes % 60).toString().padStart(2, '0')
    }

    /** "Live · 0:42 · 4 of 4 connected", or "Offline · 0:42" while the GM's own app can't reach the server. */
    fun sessionStatusText(clock: String, online: Int, total: Int, selfOffline: Boolean): String {
        val parts = mutableListOf(if (selfOffline) "Offline" else "Live")
        if (clock.isNotEmpty()) parts += clock
        if (!selfOffline && total > 0) parts += "$online of $total connected"
        return parts.joinToString(" · ")
    }

    /** Conditions that help the creature, shown in blue rather than the warning colour. */
    val GOOD_CONDITIONS = setOf("blessed", "inspired", "invisible")

    enum class ConditionTone { NONE, GOOD, BAD }

    /** NONE with no conditions, BAD if any of them hinders, otherwise GOOD. */
    fun conditionTone(conditions: List<String>?): ConditionTone = when {
        conditions.isNullOrEmpty() -> ConditionTone.NONE
        conditions.any { it.lowercase() !in GOOD_CONDITIONS } -> ConditionTone.BAD
        else -> ConditionTone.GOOD
    }

    /** A party tile's condition line: "Blessed", "Poisoned · Prone", or "No conditions". */
    fun tileConditions(conditions: List<String>?): String =
        conditions.orEmpty().joinToString(" · ").ifEmpty { "No conditions" }

    /**
     * The line under a name in the initiative list: their fate once out, death saves while down, else the first
     * condition with its rounds ("Blessed · 3 rounds left") and how many more, or "No conditions".
     */
    fun combatRowStatus(c: CombatantState): String {
        Fate.fromValue(c.fate)?.let { return it.label }
        if (!c.isMonster && c.maxHp > 0 && c.hp <= 0) return "Death saves ✓${c.deathSuccesses} ✗${c.deathFailures}"
        val conditions = c.conditions.orEmpty()
        val first = conditions.firstOrNull() ?: return "No conditions"
        val left = c.conditionRounds.orEmpty().entries.firstOrNull { it.key.equals(first, ignoreCase = true) }?.value ?: 0
        val timed = when {
            left == 1 -> "$first · 1 round left"
            left > 1 -> "$first · $left rounds left"
            else -> first
        }
        return if (conditions.size > 1) "$timed · +${conditions.size - 1}" else timed
    }

    /** The HP on the right of an initiative row: "38/52", "Down", or "—" once out of the fight. */
    fun combatRowHp(c: CombatantState): String = when {
        c.fate != null -> "—"
        c.maxHp > 0 && c.hp <= 0 -> "Down"
        c.maxHp <= 0 -> c.hpStatus.orEmpty()
        else -> "${c.hp}/${c.maxHp}"
    }

    /** "HP 38 → 33 of 52": what applying [delta] would leave them on. */
    /** "−6", "+3", "0": an HP change as the HP sheet shows it. */
    fun signedChange(n: Int): String = when { n < 0 -> "−${-n}"; n > 0 -> "+$n"; else -> "0" }

    /** The HP sheet's button: "Deal 6 damage", "Heal 3 HP", or "Choose an amount" before anything is picked. */
    fun hpApplyLabel(delta: Int): String = when {
        delta < 0 -> "Deal ${-delta} damage"
        delta > 0 -> "Heal $delta HP"
        else -> "Choose an amount"
    }

    fun hpPreview(current: Int, max: Int, delta: Int): String {
        val after = (current + delta).coerceIn(0, if (max > 0) max else Int.MAX_VALUE)
        return "HP $current → $after of $max"
    }

    /** "Wizard 7 · AC 13": a party tile's second line. */
    fun tileMeta(className: String?, level: Int, armorClass: Int): String =
        listOf(listOf(className.orEmpty(), level.toString()).filter { it.isNotBlank() }.joinToString(" "), "AC $armorClass")
            .filter { it.isNotBlank() }.joinToString(" · ")

    // ---------- loot, initiative and the player's turn order ----------

    /** The kind of item on the right of a loot card: "Consumable", "Wondrous", ... or "Item". */
    fun categoryLabel(category: Int?): String = when (category) {
        1 -> "Weapon"
        2 -> "Armour"
        3 -> "Wondrous"
        4 -> "Consumable"
        5 -> "Gear"
        else -> "Item"
    }

    /** "Potion of Healing ×2" */
    fun lootTitle(item: SessionItem): String = if (item.quantity > 1) "${item.name} ×${item.quantity}" else item.name

    /** A loot card's second line: what it does, secrets, charges and what it was set aside for. */
    fun lootMeta(item: SessionItem): String {
        val dice = parseDice(item.useRoll)
        val effect = when {
            item.useEffect == 1 && dice != null -> "Regain $dice HP"
            item.useEffect == 2 && dice != null -> "Deals $dice damage"
            else -> ""
        }
        val secrets = when {
            item.sectionCount == 1 -> "1 secret section"
            item.sectionCount > 1 -> "${item.sectionCount} secret sections"
            else -> ""
        }
        val charges = if (item.charges != null) itemBadge(item) else ""
        val from = item.preparedFor?.takeIf { it.isNotBlank() }?.let { "From $it" } ?: ""
        return listOf(effect, secrets, charges, from).filter { it.isNotEmpty() }.joinToString(" · ")
    }

    /** Who a loot item is going to before the GM hands it out: one character, or everyone. */
    const val EVERYONE = -1

    /** "Hand out loot (1 of 3 items given)" */
    fun handOutLabel(assigned: Int, total: Int): String = "Hand out loot ($assigned of $total ${if (total == 1) "item" else "items"} given)"

    /** A monster's line while rolling initiative: "HP 4 / 9 · hurt in the last fight", "HP 22 · average", "HP 22 · rolled". */
    fun initiativeHpLine(c: CombatantState, rollHp: Boolean): String = when {
        c.maxHp > 0 && c.hp in 1 until c.maxHp -> "HP ${c.hp} / ${c.maxHp} · hurt in the last fight"
        rollHp -> "HP ${c.maxHp} · rolled when you start"
        else -> "HP ${c.maxHp} · average"
    }

    /** "Init +2", "Init −1" */
    fun initBonusText(bonus: Int): String = "Init " + if (bonus >= 0) "+$bonus" else "−${-bonus}"

    enum class BannerKind { Mine, Next, Other }

    data class TurnBanner(val kind: BannerKind, val label: String, val title: String)

    /**
     * The player's banner in a fight: "You're up!", "You're next · after Ghoul", or who is acting and how many
     * turns until yours. Null while rolling initiative or with no fight.
     */
    fun playerTurnBanner(encounter: EncounterState?, characterId: Int): TurnBanner? {
        if (encounter == null || !encounter.isFighting) return null
        val order = encounter.combatants.orEmpty()
        val current = order.firstOrNull { it.id == encounter.currentCombatantId }
        val mine = order.firstOrNull { it.characterId == characterId }
        val currentName = current?.name ?: "Someone"
        return when {
            mine != null && current?.id == mine.id -> TurnBanner(BannerKind.Mine, "Your turn", "You're up!")
            mine != null && nextUp(encounter)?.id == mine.id -> TurnBanner(BannerKind.Next, "Get ready", "You're next · after $currentName")
            mine != null -> {
                val turns = turnsUntil(encounter, mine.id)
                TurnBanner(BannerKind.Other, "Now acting", if (turns == null) currentName else "$currentName · you in $turns turns")
            }
            else -> TurnBanner(BannerKind.Other, "Now acting", currentName)
        }
    }

    /** How many turns until [combatantId] acts, counting the ones who still act (defeated monsters are skipped). */
    fun turnsUntil(encounter: EncounterState, combatantId: Int): Int? {
        val order = encounter.combatants.orEmpty()
        val start = order.indexOfFirst { it.id == encounter.currentCombatantId }
        if (start < 0) return null
        var turns = 0
        for (step in 1..order.size) {
            val c = order[(start + step) % order.size]
            if (c.isOut) continue
            turns++
            if (c.id == combatantId) return turns
        }
        return null
    }

    /**
     * Whether a player's turn-order row shows its conditions as tags to tap for their rules (#137) rather than a
     * line: it has some, and isn't out of the fight or down.
     */
    fun showsConditionTags(c: CombatantState): Boolean =
        c.fate == null && !c.conditions.isNullOrEmpty() && !(!c.isMonster && c.maxHp > 0 && c.hp <= 0)

    /** A turn-order row's line for players: conditions with rounds ("Blessed · 3 rounds"), or "No conditions". */
    fun playerRowStatus(c: CombatantState): String {
        Fate.fromValue(c.fate)?.let { return it.label }
        if (!c.isMonster && c.maxHp > 0 && c.hp <= 0) return "Down"
        val conditions = c.conditions.orEmpty()
        if (conditions.isEmpty()) return "No conditions"
        return conditions.joinToString(", ") { name ->
            val left = c.conditionRounds.orEmpty().entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value ?: 0
            when {
                left == 1 -> "$name · 1 round"
                left > 1 -> "$name · $left rounds"
                else -> name
            }
        }
    }

    /** The right of a player's turn-order row: party HP as "38 / 52", a monster's look ("Bloodied"), or its fate. */
    fun playerRowRight(c: CombatantState): String = when {
        c.isMonster -> Fate.fromValue(c.fate)?.label ?: c.hpStatus.orEmpty()
        c.maxHp > 0 && c.hp <= 0 -> "Down"
        c.maxHp > 0 -> "${c.hp} / ${c.maxHp}"
        else -> ""
    }

    // ---------- recap ----------

    /** "3h 10m", "45m" */
    fun durationText(startMs: Long, endMs: Long): String {
        if (startMs <= 0 || endMs <= startMs) return "–"
        val minutes = (endMs - startMs) / 60_000
        return if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"
    }
}
