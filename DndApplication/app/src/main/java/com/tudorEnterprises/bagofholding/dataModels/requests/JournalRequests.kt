package com.tudorEnterprises.bagofholding.dataModels.requests

data class CreateJournalEntryRequest(
    val userId: Int,
    val updateTime: Long,
    val campaignId: Int,
    val title: String,
    val body: String,
    val sessionDate: String,
    val isShared: Boolean,
    /** The session this entry recaps; only the GM sets it. */
    val sessionId: Int? = null,
)

data class UpdateJournalEntryRequest(
    val userId: Int,
    val updateTime: Long,
    val entryId: Int,
    val title: String,
    val body: String,
    val sessionDate: String,
    val isShared: Boolean
)
