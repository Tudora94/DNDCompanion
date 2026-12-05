package com.tudorEnterprises.bagofholding

import com.tudorEnterprises.bagofholding.dataModels.JournalEntry
import com.tudorEnterprises.bagofholding.dataModels.JournalTag
import com.tudorEnterprises.bagofholding.dataModels.tag
import com.tudorEnterprises.bagofholding.dataStorage.journalOrder
import com.tudorEnterprises.bagofholding.dataStorage.tables.toData
import com.tudorEnterprises.bagofholding.dataStorage.tables.toEntry
import org.junit.Assert.assertEquals
import org.junit.Test

class JournalTest {

    @Test
    fun newestSessionFirstThenNewestEntry() {
        val entries = listOf(
            JournalEntry(id = 1, title = "s1 recap", sessionDate = "2026-11-17", createdTime = 100),
            JournalEntry(id = 2, title = "s2 recap", sessionDate = "2026-11-24", createdTime = 200),
            JournalEntry(id = 3, title = "s1 late note", sessionDate = "2026-11-17", createdTime = 300),
            JournalEntry(id = 4, title = "s10 recap", sessionDate = "2027-01-05", createdTime = 400)
        )
        assertEquals(listOf("s10 recap", "s2 recap", "s1 late note", "s1 recap"), entries.sortedWith(journalOrder).map { it.title })
    }

    @Test
    fun entrySurvivesLocalCacheRoundTrip() {
        val entry = JournalEntry(7, 3, 10, "Sam", true, "Session 2", "Body text", "2026-11-24", false, 5, 6)
        val data = entry.toData()
        assertEquals(7, data.entryId)
        assertEquals(3, data.campaignId)
        assertEquals(entry, data.toEntry())
    }

    @Test
    fun tagsSayWhoCanReadAnEntry() {
        assertEquals(JournalTag.SharedByGm, JournalEntry(authorUserId = 1, isDmEntry = true, isShared = true).tag())
        assertEquals(JournalTag.SharedWithParty, JournalEntry(authorUserId = 3, isShared = true).tag())
        assertEquals(JournalTag.SharedWithParty, JournalEntry(authorUserId = 2, isShared = true).tag())
        assertEquals(JournalTag.MyNote, JournalEntry(authorUserId = 2, isShared = false).tag())
    }
}
