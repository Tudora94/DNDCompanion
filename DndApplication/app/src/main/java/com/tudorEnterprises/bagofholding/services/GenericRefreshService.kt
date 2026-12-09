package com.tudorEnterprises.bagofholding.services

import android.content.Context
import android.util.Log
import com.tudorEnterprises.bagofholding.constants.UserRole
import com.tudorEnterprises.bagofholding.dataModels.responses.CampaignCharacterResponse
import com.tudorEnterprises.bagofholding.dataModels.responses.InventoryItemResponse
import com.tudorEnterprises.bagofholding.dataStorage.CampaignCharacterSqlActivity
import com.tudorEnterprises.bagofholding.dataStorage.InventorySqlActivity
import com.tudorEnterprises.bagofholding.dataStorage.tables.CampaignCharactersData
import com.tudorEnterprises.bagofholding.networking.CampaignHttp
import com.tudorEnterprises.bagofholding.networking.InventoryHttp
import kotlinx.coroutines.flow.first

class GenericRefreshService(val context: Context) {

    suspend fun fetchAndUpdateCampaignCharacters(dbCalls: CampaignCharacterSqlActivity, campaignId: Int) {
        val httpCalls = CampaignHttp(context)
        val characterList = httpCalls.getCampaignCharacters(campaignId = campaignId)

        if(characterList == null) {
            Log.e("GenericRefreshService", "Failed to fetch characters for campaign $campaignId")
            return
        }

        checkAndDeleteCharacters(characterList, dbCalls, campaignId)

        for(character in characterList) {
                dbCalls.insertCharacterData(campaignId, character.charachterName, character.id, character.updateTime, character)
        }
    }

    suspend fun fetchAndUpdateInventoryItems(dbCalls: InventorySqlActivity, id: Int, userRole: String, playerCampaignId : Int? = null) {
        val httpCalls = InventoryHttp(context)

        //check if the user is a DM, if so, fetch all items for campaign else fetch only the items for the character
        if(userRole == UserRole.DUNGEON_MASTER.role) {
            val itemList = httpCalls.getItemsForCampaign(id)

            if (itemList != null) { // retrieved list from server is not null, compare to local and delete if needed then add/ update remaining items

                checkAndDeleteItems(itemList, dbCalls, id, userRole)

                for(item in itemList) {
                    dbCalls.checkAndInsertInventoryItem(id, item.itemName, item.itemDescription, item.itemDetail, item.id, item.updateTime, item.playerId, item.itemType, item.sections, item.hiddenSectionCount, item.details, item.libraryItemId)
                }
            }
        }
        else if (userRole == UserRole.PLAYER.role) {
            val itemList = httpCalls.getItemsForPlayer(id, playerCampaignId ?: 0)

            if (itemList != null) { // retrieved list from server is not null, compare to local and delete if needed then add/ update remaining items

                checkAndDeleteItems(itemList, dbCalls, id, userRole, playerCampaignId)

                for(item in itemList) {
                    dbCalls.checkAndInsertInventoryItem(item.campaignId, item.itemName, item.itemDescription, item.itemDetail, item.id, item.updateTime, item.playerId, item.itemType, item.sections, item.hiddenSectionCount, item.details, item.libraryItemId)
                }
            }
        }
    }

    private suspend fun checkAndDeleteItems(itemList: List<InventoryItemResponse>, dbCalls: InventorySqlActivity, id: Int, userRole: String, playerCampaignId: Int? = null) {
        val localItems = dbCalls.getInventoryItemsById(id, userRole, playerCampaignId)
        val serverIds = itemList.map { it.id }.toSet()

        val itemsToDelete = localItems.first().filter { it.itemId !in serverIds }
        if(itemsToDelete.isNotEmpty()) {
            for(item in itemsToDelete) {
                Log.d("item Deletion", "deleting item ${item.itemId}")

                dbCalls.deleteItemById(item.itemId)
            }
        }
    }

    private suspend fun checkAndDeleteCharacters(characterList: List<CampaignCharacterResponse>, dbCalls: CampaignCharacterSqlActivity, campaignId: Int) {
        val localCharacters = dbCalls.getPlayersForCampaign(campaignId)
        val charactersToDelete = charactersGoneFromServer(localCharacters.first(), characterList)
        if(charactersToDelete.isNotEmpty()) {
            for(character in charactersToDelete) {
                Log.d("Character Deletion", "deleting character ${character.playerId}")

                dbCalls.deletePlayerById(character.playerId ?: 0, campaignId)
            }
        }
    }

    companion object {
        /**
         * The cached characters the server no longer has in the campaign. Matches on [CampaignCharactersData.playerId],
         * the server's character id: the row's own `id` is the Room key ("$campaignId$characterId"), and comparing that
         * removed and re-added the whole party on every refresh (#246).
         */
        fun charactersGoneFromServer(local: List<CampaignCharactersData>, server: List<CampaignCharacterResponse>): List<CampaignCharactersData> {
            val serverIds = server.map { it.id }.toSet()
            return local.filter { it.playerId !in serverIds }
        }
    }
}
