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
