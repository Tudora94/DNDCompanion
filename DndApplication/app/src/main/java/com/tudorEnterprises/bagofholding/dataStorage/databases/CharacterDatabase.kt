package com.tudorEnterprises.bagofholding.dataStorage.databases

import androidx.room.Database
import androidx.room.RoomDatabase
import com.tudorEnterprises.bagofholding.dataStorage.interfaces.CharacterDao
import com.tudorEnterprises.bagofholding.dataStorage.tables.CharacterNameData
import com.tudorEnterprises.bagofholding.dataStorage.tables.CharacterSheetData

@Database(entities = [CharacterNameData:: class, CharacterSheetData::class], version = 5)
abstract class CharacterDatabase : RoomDatabase() {
    abstract val characterDao: CharacterDao
}