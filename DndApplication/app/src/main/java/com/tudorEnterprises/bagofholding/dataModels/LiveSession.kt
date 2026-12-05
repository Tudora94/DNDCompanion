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
    val encounter: EncounterState? = null
)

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
) {
    val isMonster get() = kind == 1
}

data class SessionInfo(
    val id: Int,
    val campaignId: Int,
    val campaignName: String? = "",
    val sessionNumber: Int,
    val status: Int,
    val startedTime: Long = 0,
    val updateTime: Long = 0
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
    val items: List<SessionItem>? = emptyList()
)

data class SessionItem(
    val id: Int,
    val name: String,
    val itemType: Int = 0,
    /** Only sent to the DM. */
    val sectionCount: Int = 0,
    /** Only sent to the DM: the prepared encounter this loot was set aside for. */
    val preparedFor: String? = null
)

/** [round] is the combat round, 0 while rolling initiative, null outside combat. */
data class SessionLogEntry(val id: Int, val kind: Int, val text: String, val createdTime: Long, val round: Int? = null)

data class SessionNotice(val id: Int, val characterId: Int, val title: String, val body: String? = "")
