package com.tudorEnterprises.bagofholding.dataStorage.interfaces

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.tudorEnterprises.bagofholding.dataStorage.tables.JournalEntryData
import kotlinx.coroutines.flow.Flow

@Dao
interface JournalDao {
    @Query("SELECT * FROM JournalEntryData WHERE campaign_id = :campaignId")
    fun getEntriesForCampaign(campaignId: Int): Flow<List<JournalEntryData>>

    @Query("DELETE FROM JournalEntryData WHERE campaign_id = :campaignId")
    suspend fun deleteCampaign(campaignId: Int)

    @Upsert
    suspend fun upsertAll(entries: List<JournalEntryData>)

    /** Replaces the cached entries for a campaign with what the server returned. */
    @Transaction
    suspend fun replaceCampaign(campaignId: Int, entries: List<JournalEntryData>) {
        deleteCampaign(campaignId)
        upsertAll(entries)
    }
}
