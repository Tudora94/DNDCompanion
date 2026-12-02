package com.tudorEnterprises.dndapp.dataModels.responses

import com.tudorEnterprises.dndapp.dataModels.CharacterSheet

data class GetCharacterSheetResponse(val success: Boolean, val message: String, val sheet: CharacterSheet?)
