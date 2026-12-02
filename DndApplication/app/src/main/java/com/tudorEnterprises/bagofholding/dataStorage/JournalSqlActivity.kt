package com.tudorEnterprises.bagofholding.dataStorage

import android.content.Context
import androidx.room.Room
import com.tudorEnterprises.bagofholding.dataModels.JournalEntry
import com.tudorEnterprises.bagofholding.dataStorage.databases.JournalDatabase
import com.tudorEnterprises.bagofholding.dataStorage.tables.toData
import com.tudorEnterprises.bagofholding.dataStorage.tables.toEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class JournalSqlActivity(context: Context) {

    private val db = Room.databaseBuilder(
        context,
        JournalDatabase::class.java,
        "journal_database"
    )
        .fallbackToDestructiveMigration(true)
        .build()

    /** Cached entries for the campaign, newest session first (the same order the server uses). */
    fun getEntries(campaignId: Int): Flow<List<JournalEntry>> =
        db.journalDao.getEntriesForCampaign(campaignId).map { rows ->
            rows.mapNotNull { it.toEntry() }.sortedWith(journalOrder)
        }

    suspend fun replaceEntries(campaignId: Int, entries: List<JournalEntry>) = withContext(Dispatchers.IO) {
        db.journalDao.replaceCampaign(campaignId, entries.map { it.toData() })
    }
}

/** Newest session first; within a session, newest entry first. */
val journalOrder: Comparator<JournalEntry> =
    compareByDescending<JournalEntry> { it.sessionDate }.thenByDescending { it.createdTime }.thenByDescending { it.id }
