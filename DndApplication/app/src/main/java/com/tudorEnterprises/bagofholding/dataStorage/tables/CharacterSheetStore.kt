package com.tudorEnterprises.bagofholding.dataStorage.tables

import com.google.gson.Gson
import com.tudorEnterprises.bagofholding.dataModels.CharacterSheet

private val gson = Gson()

fun CharacterSheet.toData(): CharacterSheetData = CharacterSheetData(characterId, gson.toJson(this), updateTime)

/** The cached sheet, or null if the JSON can't be read. */
fun CharacterSheetData.toSheet(): CharacterSheet? = try {
    gson.fromJson(sheetJson, CharacterSheet::class.java)
} catch (ex: Exception) {
    null
}
