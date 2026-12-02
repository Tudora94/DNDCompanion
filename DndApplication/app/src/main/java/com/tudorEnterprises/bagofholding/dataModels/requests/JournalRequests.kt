package com.tudorEnterprises.bagofholding.dataModels.requests

data class CreateJournalEntryRequest(
    val userId: Int,
    val updateTime: Long,
    val campaignId: Int,
    val title: String,
    val body: String,
    val sessionDate: String,
    val isShared: Boolean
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
