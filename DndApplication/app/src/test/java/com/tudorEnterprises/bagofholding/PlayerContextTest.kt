package com.tudorEnterprises.bagofholding

import com.tudorEnterprises.bagofholding.objects.PlayerSeat
import com.tudorEnterprises.bagofholding.objects.PlayerTab
import com.tudorEnterprises.bagofholding.objects.playerTabsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerContextTest {
    private val seated = PlayerSeat(characterId = 7, characterName = "Mira", campaignId = 3, campaignName = "Ashes")
    private val all = listOf(PlayerTab.Table, PlayerTab.Sheet, PlayerTab.Dice, PlayerTab.Combat, PlayerTab.Journal)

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
        assertEquals(all, playerTabsFor(seated, characterId = 7))
    }

    @Test
    fun sameCampaignShowsTheTabs() {
        assertEquals(all, playerTabsFor(seated, campaignId = 3))
    }

    @Test
    fun theTabsDoNotDependOnASession() {
        // The same five tabs in the same order on every screen, so nothing moves when the GM starts a session (#241).
        assertEquals(all, playerTabsFor(seated, characterId = 7))
        assertEquals(all, playerTabsFor(seated, campaignId = 3))
        assertEquals(all, playerTabsFor(seated, characterId = 7, campaignId = 3))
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
