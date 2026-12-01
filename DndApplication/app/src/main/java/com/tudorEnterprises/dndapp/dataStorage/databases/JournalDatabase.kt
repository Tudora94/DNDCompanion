package com.tudorEnterprises.dndapp.dataStorage.databases

import androidx.room.Database
import androidx.room.RoomDatabase
import com.tudorEnterprises.dndapp.dataStorage.interfaces.JournalDao
import com.tudorEnterprises.dndapp.dataStorage.tables.JournalEntryData

@Database(entities = [JournalEntryData::class], version = 1)
abstract class JournalDatabase : RoomDatabase() {
    abstract val journalDao: JournalDao
}
