package com.tudorEnterprises.bagofholding.dataModels

/** GM tools (#176 sections 3 and 4): NPCs and the GM's monster library, matching the server's Gm models. */

enum class NpcStatus(val value: Int, val label: String) {
    Alive(1, "Alive"), Dead(2, "Dead"), Missing(3, "Missing"), Captured(4, "Captured");

    companion object {
        fun fromValue(value: Int): NpcStatus = entries.firstOrNull { it.value == value } ?: Alive
    }
}

enum class NpcAttitude(val value: Int, val label: String) {
    Friendly(1, "Friendly"), Neutral(2, "Neutral"), Hostile(3, "Hostile");

    companion object {
        fun fromValue(value: Int): NpcAttitude? = entries.firstOrNull { it.value == value }
    }
}

/** A campaign that has a copy of an NPC or encounter kept in GM tools (#238). */
data class CampaignCopy(val campaignId: Int = 0, val campaignName: String? = "")

data class NpcSection(val id: Int = 0, val title: String = "", val body: String = "", val isRevealed: Boolean = false)

data class Npc(
    val id: Int = 0,
    /** Null for one kept in GM tools, not in a campaign yet (#222). */
    val campaignId: Int? = null,
    val campaignName: String? = "",
    val name: String = "",
    /** What the party calls them while their real name is secret. */
    val shownName: String? = null,
    val nameRevealed: Boolean = true,
    val role: String? = "",
    val location: String? = "",
    val faction: String? = "",
    val status: Int = NpcStatus.Alive.value,
    val attitude: Int = 0,
    val statMonsterId: Int? = null,
    val statMonsterName: String? = null,
    val maxHp: Int = 4,
    val currentHp: Int = 4,
    val armorClass: Int = 10,
    val initiativeBonus: Int = 0,
    val description: String? = "",
    val notes: String? = "",
    val introduced: Boolean = false,
    val sections: List<NpcSection>? = emptyList(),
    val usedIn: List<String>? = emptyList(),
    /** For one kept in GM tools: the campaigns that have a copy (#238). */
    val inCampaigns: List<CampaignCopy>? = emptyList(),
) {
    /** True while the party knows them only by their cover name. */
    val nameHidden: Boolean get() = !nameRevealed && !shownName.isNullOrBlank()
    /** The name the party knows them by. */
    val partyName: String get() = if (nameHidden) shownName!! else name
}

/** An NPC as the party knows them. */
data class KnownNpc(val id: Int, val name: String, val description: String? = "", val sections: List<NpcSection>? = emptyList())

data class MonsterAttack(val name: String = "", val toHit: Int? = null, val damage: String? = "")

data class Monster(
    val id: Int = 0,
    val name: String = "",
    val shownName: String? = null,
    val hp: Int = 1,
    val hpDice: String? = null,
    val armorClass: Int = 10,
    val initiativeBonus: Int = 0,
    val cr: String? = null,
    val abilities: String? = "",
    val attacks: List<MonsterAttack>? = emptyList(),
    val usedIn: List<String>? = emptyList(),
    /** The SRD monster this is a copy of (#266); null for monsters the GM made. */
    val srdKey: String? = null,
)

data class SaveNpcRequest(
    val userId: Int,
    val id: Int,
    val campaignId: Int?,
    val name: String,
    val shownName: String?,
    val role: String,
    val location: String,
    val faction: String,
    val status: Int,
    val attitude: Int,
    val statMonsterId: Int?,
    val maxHp: Int,
    val currentHp: Int?,
    val armorClass: Int,
    val initiativeBonus: Int,
    val description: String,
    val notes: String,
    val sections: List<NpcSection>,
)

data class NpcRequest(val userId: Int, val npcId: Int)
data class CopyNpcRequest(val userId: Int, val npcId: Int, val toCampaignId: Int)
data class MoveNpcToCampaignRequest(val userId: Int, val npcId: Int, val campaignId: Int)
data class SetNpcSectionRevealedRequest(val userId: Int, val sectionId: Int, val isRevealed: Boolean)

data class SaveMonsterRequest(
    val userId: Int,
    val id: Int,
    val name: String,
    val shownName: String?,
    val hp: Int,
    val hpDice: String?,
    val armorClass: Int,
    val initiativeBonus: Int,
    val cr: String?,
    val abilities: String,
    val attacks: List<MonsterAttack>,
    /** Only when creating: the SRD monster it's a copy of. The server keeps it through later edits. */
    val srdKey: String? = null,
)

data class GetNpcsResponse(val success: Boolean = false, val message: String? = "", val npcs: List<Npc>? = null)
data class GetKnownNpcsResponse(val success: Boolean = false, val message: String? = "", val npcs: List<KnownNpc>? = null)
data class GetMonstersResponse(val success: Boolean = false, val message: String? = "", val monsters: List<Monster>? = null)
data class GmActionResponse(val success: Boolean = false, val message: String? = "", val id: Int = 0)

private fun signed(n: Int) = if (n >= 0) "+$n" else "$n"

/** "CR 3 · AC 14 · HP 45 · Init +2" */
fun Monster.statLine(): String = listOfNotNull(cr?.takeIf { it.isNotBlank() }?.let { "CR $it" }, "AC $armorClass", "HP $hp", "Init ${signed(initiativeBonus)}").joinToString(" · ")

/** "AC 10 · HP 4 of 9 · Init +0" */
fun Npc.statLine(): String = "AC $armorClass · HP $currentHp of $maxHp · Init ${signed(initiativeBonus)}"

/** The NPC list's second line: "Innkeeper · The Gilded Stag", or "No role yet". */
fun Npc.roleLine(): String = listOfNotNull(role?.takeIf { it.isNotBlank() }, location?.takeIf { it.isNotBlank() }).joinToString(" · ").ifEmpty { "No role yet" }

/** The tag on an NPC's row: their status if not alive, otherwise whether the party has met them. */
fun Npc.tag(): String = when {
    status != NpcStatus.Alive.value -> NpcStatus.fromValue(status).label
    !introduced -> "Not met"
    nameHidden || sections.orEmpty().any { !it.isRevealed } -> "Met · secrets kept"
    else -> "Met"
}

/** What the "With the party" card says. */
fun Npc.partyText(): String = when {
    !introduced -> "The party hasn't met ${shownName?.takeIf { it.isNotBlank() } ?: name} yet."
    nameHidden -> "The party knows them as \"$shownName\". Their real name is still secret."
    else -> {
        val hidden = sections.orEmpty().count { !it.isRevealed }
        "The party knows them as $name." + if (hidden > 0) " $hidden secret${if (hidden == 1) "" else "s"} still hidden." else ""
    }
}

/** Search in GM tools: name, cover name, role, location or faction. */
fun List<Npc>.matchingNpcs(query: String): List<Npc> {
    val q = query.trim()
    if (q.isEmpty()) return this
    return filter { n -> listOfNotNull(n.name, n.shownName, n.role, n.location, n.faction).any { it.contains(q, ignoreCase = true) } }
}

fun List<Monster>.matchingMonsters(query: String): List<Monster> {
    val q = query.trim()
    if (q.isEmpty()) return this
    return filter { m -> listOfNotNull(m.name, m.shownName).any { it.contains(q, ignoreCase = true) } }
}

/** "Used in Crypt (Ashen Saint)." or "Not in any prepared encounter yet." */
fun usedInEncounters(usedIn: List<String>?): String =
    if (usedIn.isNullOrEmpty()) "Not in any prepared encounter yet." else "Used in " + usedIn.joinToString(", ") + "."

/** The delete warning for a monster: which encounters lose it. */
fun monsterDeleteWarning(usedIn: List<String>?): String = when (usedIn.orEmpty().size) {
    0 -> "It isn't in any prepared encounter. This can't be undone."
    1 -> "It's in ${usedIn!![0]}. Deleting it takes it out of that encounter. This can't be undone."
    else -> "It's in ${usedIn!!.joinToString(", ")}. Deleting it takes it out of those encounters. This can't be undone."
}

/** Parses an attack's to-hit text ("+4", "4", "-1"); blank is null. Returns false as the second value if it can't be read. */
fun parseToHit(text: String): Pair<Int?, Boolean> {
    val t = text.trim().removePrefix("+")
    if (t.isEmpty()) return null to true
    val n = t.toIntOrNull() ?: return null to false
    return if (n in -10..30) n to true else null to false
}

/** NPCs grouped under their campaign's name, campaigns in the order they come (the server sorts by campaign). */
fun List<Npc>.groupedByCampaign(): List<Pair<String, List<Npc>>> =
    groupBy { it.campaignId }.values.map { group ->
        (if (group.first().campaignId == null) NOT_IN_A_CAMPAIGN else group.first().campaignName?.takeIf { it.isNotBlank() } ?: "Campaign") to group
    }

/** The heading for NPCs and encounters kept in GM tools, not in a campaign yet (#222). */
const val NOT_IN_A_CAMPAIGN = "Not in a campaign yet"

/** A campaign the GM runs, for choosing where an NPC goes or what to copy them to. */
data class GmCampaign(val id: Int, val name: String)
