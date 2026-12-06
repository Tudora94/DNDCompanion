package com.tudorEnterprises.bagofholding

import com.tudorEnterprises.bagofholding.objects.PlayerSeat
import com.tudorEnterprises.bagofholding.objects.PlayerTab
import com.tudorEnterprises.bagofholding.objects.playerTabsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerContextTest {
    private val seated = PlayerSeat(characterId = 7, characterName = "Mira", campaignId = 3, campaignName = "Ashes")
    private val away = listOf(PlayerTab.Sheet, PlayerTab.Dice, PlayerTab.Combat, PlayerTab.Journal)

    @Test
    fun noCharacterOpenShowsNoTabs() {
        assertTrue(playerTabsFor(null, characterId = 7).isEmpty())
    }

    @Test
    fun characterWithoutCampaignShowsNoTabs() {
        assertTrue(playerTabsFor(seated.copy(campaignId = null), characterId = 7).isEmpty())
    }

    @Test
    fun sameCharacterShowsTheTabs() {
        assertEquals(away, playerTabsFor(seated, characterId = 7))
    }

    @Test
    fun sameCampaignShowsTheTabs() {
        assertEquals(away, playerTabsFor(seated, campaignId = 3))
    }

    @Test
    fun aLiveSessionSwapsTheJournalForTheTable() {
        assertEquals(
            listOf(PlayerTab.Table, PlayerTab.Sheet, PlayerTab.Dice, PlayerTab.Combat),
            playerTabsFor(seated, characterId = 7, sessionLive = true),
        )
    }

    @Test
    fun anotherCharacterOrCampaignShowsNoTabs() {
        assertTrue(playerTabsFor(seated, characterId = 8).isEmpty())
        assertTrue(playerTabsFor(seated, campaignId = 4).isEmpty())
        assertTrue(playerTabsFor(seated, characterId = 7, campaignId = 4).isEmpty())
    }

    @Test
    fun screenAboutNothingShowsNoTabs() {
        assertTrue(playerTabsFor(seated).isEmpty())
    }
}
