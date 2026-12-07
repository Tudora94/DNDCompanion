package com.tudorEnterprises.bagofholding

import com.tudorEnterprises.bagofholding.dataModels.responses.Player
import com.tudorEnterprises.bagofholding.dataStorage.tables.CharacterNameData
import com.tudorEnterprises.bagofholding.services.CharacterRefreshService.Companion.needsUpdate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When the server's copy of a character replaces the one on the phone (#218). */
class CharacterRefreshTest {
    private val local = CharacterNameData(characterName = "Mira", syncCharacterId = 7, updateTime = 100, campaignId = null, campaignName = "")

    @Test
    fun aCharacterOnlyOnTheServerIsSaved() {
        assertTrue(needsUpdate(null, Player(7, null, "Mira", 100)))
    }

    @Test
    fun aNewerServerCopyReplacesTheLocalOne() {
        assertTrue(needsUpdate(local, Player(7, null, "Mira", 101)))
    }

    @Test
    fun anUnchangedCharacterIsLeftAlone() {
        assertFalse(needsUpdate(local, Player(7, null, "Mira", 100)))
    }

    @Test
    fun joiningInTheWizardIsPickedUpThoughTheTimesMatch() {
        // The wizard saves the character locally with the update time it sent; the server joins the campaign with that same time.
        assertTrue(needsUpdate(local, Player(7, 3, "Mira", 100, "Ashes")))
    }

    @Test
    fun leavingACampaignIsPickedUpToo() {
        assertTrue(needsUpdate(local.copy(campaignId = 3, campaignName = "Ashes"), Player(7, null, "Mira", 100)))
    }
}
