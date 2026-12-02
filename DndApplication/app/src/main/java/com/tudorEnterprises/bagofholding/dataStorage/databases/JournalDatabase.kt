package com.tudorEnterprises.bagofholding.dataStorage.databases

import androidx.room.Database
import androidx.room.RoomDatabase
import com.tudorEnterprises.bagofholding.dataStorage.interfaces.JournalDao
import com.tudorEnterprises.bagofholding.dataStorage.tables.JournalEntryData

@Database(entities = [JournalEntryData::class], version = 1)
abstract class JournalDatabase : RoomDatabase() {
    abstract val journalDao: JournalDao
}
