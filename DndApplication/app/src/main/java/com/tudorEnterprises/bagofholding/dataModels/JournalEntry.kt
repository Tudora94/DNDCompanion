package com.tudorEnterprises.bagofholding.dataModels

/** A campaign journal entry, matching the server's JournalEntry. */
data class JournalEntry(
    val id: Int = 0,
    val campaignId: Int = 0,
    val authorUserId: Int = 0,
    val authorName: String? = "",
    /** True if the author is the campaign's DM. */
    val isDmEntry: Boolean = false,
    val title: String = "",
    val body: String? = "",
    /** yyyy-MM-dd */
    val sessionDate: String = "",
    val isShared: Boolean = true,
    val createdTime: Long = 0,
    val updateTime: Long = 0
)

/** The tag shown on a journal entry: who can read it. */
enum class JournalTag(val label: String) { SharedByGm("Shared by GM"), SharedWithParty("Shared with party"), MyNote("My note") }

fun JournalEntry.tag(): JournalTag = when {
    !isShared -> JournalTag.MyNote // other people's private entries never reach this phone
    isDmEntry -> JournalTag.SharedByGm
    else -> JournalTag.SharedWithParty
}
