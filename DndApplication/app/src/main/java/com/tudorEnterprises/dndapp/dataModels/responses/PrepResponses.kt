package com.tudorEnterprises.dndapp.dataModels.responses

import com.tudorEnterprises.dndapp.dataModels.PreparedEncounter

data class GetPreparedEncountersResponse(val success: Boolean, val message: String?, val encounters: List<PreparedEncounter>?)

data class PrepActionResponse(val success: Boolean, val message: String?, val id: Int)
