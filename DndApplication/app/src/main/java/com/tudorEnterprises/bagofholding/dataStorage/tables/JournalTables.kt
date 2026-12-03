package com.tudorEnterprises.bagofholding.dataStorage.tables

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.google.gson.Gson
import com.tudorEnterprises.bagofholding.dataModels.JournalEntry

/** A cached journal entry, stored as the server's JSON. */
@Entity
data class JournalEntryData(
    @PrimaryKey @ColumnInfo(name = "entry_id") val entryId: Int,
    @ColumnInfo(name = "campaign_id") val campaignId: Int,
    @ColumnInfo(name = "entry_json") val entryJson: String
)

private val gson = Gson()

fun JournalEntry.toData() = JournalEntryData(id, campaignId, gson.toJson(this))

fun JournalEntryData.toEntry(): JournalEntry? = try {
    gson.fromJson(entryJson, JournalEntry::class.java)
} catch (ex: Exception) {
    null
}
