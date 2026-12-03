package com.tudorEnterprises.bagofholding.dataModels.responses

data class SessionActionResponse(val success: Boolean, val message: String?, val sessionId: Int)

data class EndSessionResponse(
    val success: Boolean,
    val message: String?,
    val sessionId: Int,
    val recapTitle: String?,
    val recapBody: String?
)
