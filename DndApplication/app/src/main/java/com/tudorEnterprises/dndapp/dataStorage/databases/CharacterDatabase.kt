package com.tudorEnterprises.dndapp.dataStorage.databases

import androidx.room.Database
import androidx.room.RoomDatabase
import com.tudorEnterprises.dndapp.dataStorage.interfaces.CharacterDao
import com.tudorEnterprises.dndapp.dataStorage.tables.CharacterNameData
import com.tudorEnterprises.dndapp.dataStorage.tables.CharacterSheetData

@Database(entities = [CharacterNameData:: class, CharacterSheetData::class], version = 5)
abstract class CharacterDatabase : RoomDatabase() {
    abstract val characterDao: CharacterDao
}