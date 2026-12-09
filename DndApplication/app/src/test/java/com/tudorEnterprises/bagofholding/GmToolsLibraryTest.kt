package com.tudorEnterprises.bagofholding

import com.tudorEnterprises.bagofholding.dataModels.CampaignCopy
import com.tudorEnterprises.bagofholding.dataModels.Npc
import com.tudorEnterprises.bagofholding.dataModels.NpcAttitude
import com.tudorEnterprises.bagofholding.dataModels.NpcLibraryFilter
import com.tudorEnterprises.bagofholding.dataModels.NpcStatus
import com.tudorEnterprises.bagofholding.dataModels.PreparedEncounter
import com.tudorEnterprises.bagofholding.dataModels.gmToolsEncountersFor
import com.tudorEnterprises.bagofholding.dataModels.gmToolsNpcsFor
import com.tudorEnterprises.bagofholding.dataModels.inCampaignsLine
import com.tudorEnterprises.bagofholding.dataModels.stateLine
import com.tudorEnterprises.bagofholding.ui.dialogs.libraryCountLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Picking NPCs and encounters kept in GM tools from inside a campaign (#238). */
class GmToolsLibraryTest {
    private val lostMine = CampaignCopy(7, "Lost Mine")
    private val frostmaw = CampaignCopy(8, "Frostmaw")

    private val sildar = Npc(1, name = "Sildar", role = "Knight", status = NpcStatus.Captured.value, attitude = NpcAttitude.Friendly.value, inCampaigns = listOf(lostMine))
    private val glasstaff = Npc(2, name = "Glasstaff", location = "Tresendar Manor", status = NpcStatus.Alive.value, attitude = NpcAttitude.Hostile.value)
    private val toblen = Npc(3, name = "Toblen", role = "Innkeeper", inCampaigns = listOf(frostmaw))
    // Already in a campaign: never offered, as it isn't kept in GM tools.
    private val campaignNpc = Npc(4, campaignId = 7, name = "Sildar (Lost Mine)")
    private val npcs = listOf(sildar, glasstaff, toblen, campaignNpc)

    private fun names(filter: NpcLibraryFilter, campaignId: Int = 7) = npcs.gmToolsNpcsFor(campaignId, filter).map { it.name }

    @Test
    fun onlyGmToolsNpcsAreOffered() {
        assertEquals(listOf("Sildar", "Glasstaff", "Toblen"), names(NpcLibraryFilter()))
    }

    @Test
    fun statusAndAttitudeFilters() {
        assertEquals(listOf("Sildar"), names(NpcLibraryFilter(status = NpcStatus.Captured)))
        assertEquals(listOf("Glasstaff", "Toblen"), names(NpcLibraryFilter(status = NpcStatus.Alive)))
        assertEquals(listOf("Glasstaff"), names(NpcLibraryFilter(attitude = NpcAttitude.Hostile)))
        // Toblen has no attitude set, so an attitude filter leaves him out.
        assertEquals(emptyList<String>(), names(NpcLibraryFilter(attitude = NpcAttitude.Neutral)))
        assertEquals(listOf("Glasstaff"), names(NpcLibraryFilter(status = NpcStatus.Alive, attitude = NpcAttitude.Hostile)))
    }

    @Test
    fun searchCoversNameRoleAndPlace() {
        assertEquals(listOf("Glasstaff"), names(NpcLibraryFilter(query = "tresendar")))
        assertEquals(listOf("Toblen"), names(NpcLibraryFilter(query = " INNKEEPER ")))
        assertEquals(emptyList<String>(), names(NpcLibraryFilter(query = "innkeeper", status = NpcStatus.Dead)))
    }

    @Test
    fun onlyWhatTheCampaignAlreadyHas() {
        assertEquals(listOf("Sildar"), names(NpcLibraryFilter(onlyInCampaign = true), campaignId = 7))
        assertEquals(listOf("Toblen"), names(NpcLibraryFilter(onlyInCampaign = true), campaignId = 8))
        assertEquals(emptyList<String>(), names(NpcLibraryFilter(onlyInCampaign = true), campaignId = 99))
        val filter = NpcLibraryFilter(query = "s", status = NpcStatus.Alive, onlyInCampaign = true)
        assertTrue(filter.hasChips)
        assertEquals(NpcLibraryFilter(query = "s"), filter.clearedChips())
        assertFalse(NpcLibraryFilter(query = "s").hasChips)
    }

    @Test
    fun linesOnEachRow() {
        assertEquals("Captured · Friendly", sildar.stateLine())
        assertEquals("Alive", toblen.stateLine())
        assertEquals("Already in this campaign", inCampaignsLine(listOf(frostmaw, lostMine), 7))
        assertEquals("In Frostmaw", inCampaignsLine(listOf(frostmaw), 7))
        assertEquals("In Frostmaw, Lost Mine", inCampaignsLine(listOf(frostmaw, lostMine), 99))
        assertEquals("Not in any campaign yet", inCampaignsLine(null, 7))
        assertEquals("Not in any campaign yet", inCampaignsLine(emptyList(), 7))
    }

    @Test
    fun encounters() {
        val ambush = PreparedEncounter(1, null, "Goblin ambush", notes = "On the Triboar Trail", inCampaigns = listOf(lostMine))
        val cragmaw = PreparedEncounter(2, null, "Cragmaw hideout")
        val campaigns = PreparedEncounter(3, 7, "Goblin ambush")
        val all = listOf(ambush, cragmaw, campaigns)
        fun names(query: String, only: Boolean) = all.gmToolsEncountersFor(7, query, only).map { it.name }
        assertEquals(listOf("Goblin ambush", "Cragmaw hideout"), names("", false))
        assertEquals(listOf("Goblin ambush"), names("triboar", false))
        assertEquals(listOf("Goblin ambush"), names("", true))
        assertEquals(emptyList<String>(), names("cragmaw", true))
    }

    @Test
    fun countLineNamesWhatItCounts() {
        assertEquals("1 NPC", libraryCountLine(1, 1, "NPC"))
        assertEquals("4 encounters", libraryCountLine(4, 4, "encounter"))
        assertEquals("Showing 2 of 4", libraryCountLine(2, 4, "encounter"))
    }
}
