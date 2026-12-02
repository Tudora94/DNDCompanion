package com.tudorEnterprises.bagofholding.dataModels.responses

import com.tudorEnterprises.bagofholding.dataModels.PreparedEncounter

data class GetPreparedEncountersResponse(val success: Boolean, val message: String?, val encounters: List<PreparedEncounter>?)

data class PrepActionResponse(val success: Boolean, val message: String?, val id: Int)
