package com.tudorEnterprises.bagofholding

import com.tudorEnterprises.bagofholding.dataModels.responses.CampaignCharacterResponse
import com.tudorEnterprises.bagofholding.dataStorage.tables.CampaignCharactersData
import com.tudorEnterprises.bagofholding.services.GenericRefreshService.Companion.charactersGoneFromServer
import org.junit.Assert.assertEquals
import org.junit.Test

/** Which cached party members a refresh removes (#246). */
class PartyCacheTest {
    // Cached rows are keyed "$campaignId$characterId": campaign 1's characters 1 and 2 are rows 11 and 12.
    private fun cached(characterId: Int) =
        CampaignCharactersData(id = "1$characterId".toInt(), userId = "5", campaignId = 1, playerId = characterId, characterName = "C$characterId")

    private fun server(characterId: Int) = CampaignCharacterResponse(characterId, "user", "First", "C$characterId", 100)

    @Test
    fun characterStillInTheCampaignIsKept() {
        assertEquals(emptyList<CampaignCharactersData>(), charactersGoneFromServer(listOf(cached(1), cached(2)), listOf(server(1), server(2))))
    }

    @Test
    fun characterThatLeftIsRemoved() {
        assertEquals(listOf(2), charactersGoneFromServer(listOf(cached(1), cached(2)), listOf(server(1))).map { it.playerId })
    }

    @Test
    fun emptyServerListRemovesEveryone() {
        assertEquals(listOf(1, 2), charactersGoneFromServer(listOf(cached(1), cached(2)), emptyList()).map { it.playerId })
    }
}
