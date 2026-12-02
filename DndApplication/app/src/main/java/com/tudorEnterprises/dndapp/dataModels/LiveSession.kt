package com.tudorEnterprises.dndapp.dataModels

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
    val notices: List<SessionNotice>? = emptyList()
)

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
    val sectionCount: Int = 0
)

data class SessionLogEntry(val id: Int, val kind: Int, val text: String, val createdTime: Long)

data class SessionNotice(val id: Int, val characterId: Int, val title: String, val body: String? = "")
