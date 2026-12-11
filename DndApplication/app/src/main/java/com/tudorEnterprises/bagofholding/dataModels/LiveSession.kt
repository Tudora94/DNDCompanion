package com.tudorEnterprises.bagofholding.dataModels

/** The live state of a campaign's session, matching the server's LiveSessionResponse. */
data class LiveSessionState(
    val success: Boolean = false,
    val message: String? = "",
    /** Null when the campaign has no live session. */
    val session: SessionInfo? = null,
    val isDm: Boolean = false,
    val attendees: List<Attendee>? = emptyList(),
    /** DM only, newest first. */
    val events: List<SessionLogEntry>? = emptyList(),
    /** DM only: campaign items nobody holds yet. */
    val loot: List<SessionItem>? = emptyList(),
    /** Unseen pop-ups for this user's characters. */
    val notices: List<SessionNotice>? = emptyList(),
    /** The active fight, or null. */
    val encounter: EncounterState? = null,
    /** The open roll request, if any. A player gets it only while one of their characters is asked. */
    val rollRequest: RollRequestState? = null,
    /** Coins in the party fund (gp). */
    val partyGold: Int = 0,
    /** GM only: gold from finished fights' prepared encounters, waiting to be given out or skipped (#222). */
    val encounterGold: List<EncounterGold>? = emptyList(),
)

/** Gold a finished fight's prepared encounter carried, ready to split in the Loot tab. */
data class EncounterGold(val encounterId: Int, val name: String = "", val gold: Int = 0)

/**
 * A roll the GM asked for. Kind 1 = ability check, 2 = saving throw. The GM gets the DC and everyone's results;
 * a player gets the DC as 0 and only their own characters' rows.
 */
data class RollRequestState(
    val id: Int,
    val kind: Int,
    val ability: String = "",
    val dc: Int = 0,
    val everyone: Boolean = false,
    val results: List<RollResultState>? = emptyList(),
)

/** [total] is null until they send it; [passed] is GM only. */
data class RollResultState(val characterId: Int, val name: String = "", val total: Int? = null, val passed: Boolean? = null, val bonus: Int = 0)

/** One of a monster's attacks, GM only. */
data class CombatAttack(val name: String = "", val toHit: Int? = null, val damage: String? = "")

/** A fight. Status 1 = rolling initiative, 2 = fighting. */
data class EncounterState(
    val id: Int,
    val status: Int,
    val round: Int = 1,
    val currentCombatantId: Int? = null,
    /** Initiative order once fighting; joining order while rolling. */
    val combatants: List<CombatantState>? = emptyList()
) {
    val isRolling get() = status == 1
    val isFighting get() = status == 2
}

/** Kind 0 = character, 1 = monster. Players get monsters' HP, max HP and AC as 0 and only [hpStatus]. */
data class CombatantState(
    val id: Int,
    val kind: Int,
    val characterId: Int? = null,
    val name: String,
    val initiative: Int? = null,
    val initiativeBonus: Int = 0,
    val hp: Int = 0,
    val maxHp: Int = 0,
    val tempHp: Int = 0,
    val armorClass: Int = 0,
    val hpStatus: String? = "",
    val conditions: List<String>? = emptyList(),
    /** GM only: the real name while players see [name] as a cover name. */
    val realName: String? = null,
    /** GM only: the NPC this is, if any. */
    val npcId: Int? = null,
    /** Rounds left on timed conditions. Conditions not listed last until removed. */
    val conditionRounds: Map<String, Int>? = emptyMap(),
    /** What happened to an NPC at 0 HP: 1 dead, 2 knocked out, 3 fled. */
    val fate: Int? = null,
    /** Characters at 0 HP: their death saves. */
    val deathSuccesses: Int = 0,
    val deathFailures: Int = 0,
    /** GM only: the stat block's attacks and other abilities. */
    val attacks: List<CombatAttack>? = emptyList(),
    val abilities: String? = null,
) {
    val isMonster get() = kind == 1
    /** Out of the fight: a monster at 0 HP or one the GM decided the fate of. */
    val isOut get() = isMonster && (fate != null || hpStatus == "Down" || (maxHp > 0 && hp <= 0))
}

data class SessionInfo(
    val id: Int,
    val campaignId: Int,
    val campaignName: String? = "",
    val sessionNumber: Int,
    val status: Int,
    val startedTime: Long = 0,
    val updateTime: Long = 0,
    /** The GM has called a short rest that hasn't ended: players spend Hit Dice on their phones. */
    val shortRest: Boolean = false,
)

data class Attendee(
    val characterId: Int,
    val ownerUserId: Int,
    val name: String,
    val className: String? = "",
    val level: Int = 1,
    val currentHp: Int = 0,
    val maxHp: Int = 0,
    val tempHp: Int = 0,
    val armorClass: Int = 10,
    val conditions: List<String>? = emptyList(),
    /** Only filled in for this user's own characters. */
    val items: List<SessionItem>? = emptyList(),
    /** Whether their app has checked in during the last 20 seconds. */
    val online: Boolean = true,
    /** Death saves while at 0 HP (0-3 each). */
    val deathSuccesses: Int = 0,
    val deathFailures: Int = 0,
    // Hit Dice and spell slots, as on the character's sheet (#135).
    val hitDie: Int = 8,
    val hitDiceSpent: Int = 0,
    val constitution: Int = 10,
    val spellSlots: List<Int>? = null,
    val spellSlotsUsed: List<Int>? = null,
    val pactMagic: Boolean = false,
) {
    val isDown get() = maxHp > 0 && currentHp <= 0
}

data class SessionItem(
    val id: Int,
    val name: String,
    val itemType: Int = 0,
    /** Only sent to the DM. */
    val sectionCount: Int = 0,
    /** Only sent to the DM: the prepared encounter this loot was set aside for. */
    val preparedFor: String? = null,
    /** 1 Weapon, 2 Armour, 3 Wondrous, 4 Consumable, 5 Gear, or null. */
    val category: Int? = null,
    val quantity: Int = 1,
    /** Null if the item has no charges. */
    val charges: Int? = null,
    val maxCharges: Int? = null,
    /** 0 none, 1 heals, 2 deals damage, 3 other. */
    val useEffect: Int = 0,
    /** e.g. "2d4+2". */
    val useRoll: String? = null,
)

/** [round] is the combat round, 0 while rolling initiative, null outside combat. */
data class SessionLogEntry(val id: Int, val kind: Int, val text: String, val createdTime: Long, val round: Int? = null, val canUndo: Boolean = false)

/** [kind]: 0 general, 1 item received, 2 secret revealed, 3 someone new, 4 coins. */
data class SessionNotice(val id: Int, val characterId: Int, val title: String, val body: String? = "", val kind: Int = 0)
