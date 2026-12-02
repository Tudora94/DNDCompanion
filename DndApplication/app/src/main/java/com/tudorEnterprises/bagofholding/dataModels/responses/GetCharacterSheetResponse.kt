package com.tudorEnterprises.bagofholding.dataModels.responses

import com.tudorEnterprises.bagofholding.dataModels.CharacterSheet

data class GetCharacterSheetResponse(val success: Boolean, val message: String, val sheet: CharacterSheet?)
