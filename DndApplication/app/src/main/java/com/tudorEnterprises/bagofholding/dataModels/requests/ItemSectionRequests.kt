package com.tudorEnterprises.bagofholding.dataModels.requests

data class AddItemSectionRequest(
    val userId: Int,
    val updateTime: Long,
    val itemId: Int,
    val title: String,
    val body: String,
    val isRevealed: Boolean = false
)

data class SetSectionRevealedRequest(
    val userId: Int,
    val updateTime: Long,
    val sectionId: Int,
    val isRevealed: Boolean
)
