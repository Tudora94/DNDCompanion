package com.tudorEnterprises.bagofholding.dataModels.responses

data class CreateCampaignResponse (val campaignId: Int, val userId: Int, val name: String, val updateTime: Long, val archived: Boolean = false)