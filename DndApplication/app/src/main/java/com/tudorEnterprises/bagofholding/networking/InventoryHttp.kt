package com.tudorEnterprises.bagofholding.networking

import android.content.Context
import android.util.Log
import com.tudorEnterprises.bagofholding.dataModels.requests.AddItemSectionRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.AddItemToPlayerRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.SetSectionRevealedRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.CreateItemRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.GiveItemToCampaignRequest
import com.tudorEnterprises.bagofholding.dataModels.responses.InventoryItemResponse
import com.tudorEnterprises.bagofholding.dataModels.requests.UpdateItemRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.SetNameRevealedRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.ItemChargeRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.GiveItemToCharacterRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.AddLibraryItemToCampaignRequest
import com.tudorEnterprises.bagofholding.dataModels.responses.LibraryItemResponse
import com.tudorEnterprises.bagofholding.objects.InventoryItem
import com.tudorEnterprises.bagofholding.objects.RetroFitHttpCharacterClient
import com.tudorEnterprises.bagofholding.objects.SecureStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class InventoryHttp(val context: Context) {
    private val InventoryService =
        RetroFitHttpCharacterClient.RetroFitHttpInventoryClient.create(context)

    suspend fun createNewItem(campaignId: Int?, item: InventoryItem, updateTime: Long, saveToLibrary: Boolean = false): Int {
        val userId = SecureStorage.getUserId(context).toInt()
        val response = try {
            withContext(Dispatchers.IO) {
                InventoryService.createInventoryItem(
                    CreateItemRequest(
                        userId,
                        updateTime,
                        campaignId,
                        item.name,
                        item.description,
                        item.detail,
                        item.itemType.value,
                        item.sections.filter { it.title.isNotBlank() || it.body.isNotBlank() },
                        item.details,
                        saveToLibrary,
                    )
                )
            }
        } catch (e: java.io.IOException) {
            Log.e("InventoryHttp", "Failed to create item: ${e.message}")
            return 0
        }

        return if (response.isSuccessful) {
            Log.i("InventoryHttp", "itemId = ${response.body()?.itemId}")
            response.body()?.itemId ?: 0
        } else {
            Log.e("InventoryHttp", "Failed to create item (${response.code()}): ${response.errorBody()?.string()}")
            0
        }

    }

    suspend fun getItemsForCampaign(campaignId: Int): List<InventoryItemResponse>? {
        val userId = SecureStorage.getUserId(context).toInt()

        val response = withContext(Dispatchers.IO) {
            InventoryService.getItemsForCampaign(campaignId, userId)
        }

        return if (response.isSuccessful && response.body()?.success == true) {
            response.body()?.inventoryItems ?: emptyList()
        } else {
            Log.e(
                "InventoryHttp",
                "Failed to fetch items for campaign: ${response.errorBody()?.string()}"
            )
            null
        }
    }

    suspend fun getItemsForPlayer(playerId: Int?, campaignId: Int): List<InventoryItemResponse>? {
        val userId = SecureStorage.getUserId(context).toInt()

        val response = withContext(Dispatchers.IO) {
            InventoryService.getItemsForPlayer(playerId, userId, campaignId)
        }

        return if (response.isSuccessful && response.body()?.success == true) {
            response.body()?.inventoryItems ?: emptyList()
        } else {
            Log.e(
                "InventoryHttp",
                "Failed to fetch items for player: ${response.errorBody()?.string()}"
            )
            null
        }
    }

    suspend fun deleteItem(itemId: Int): Boolean {
        Log.d("InventoryHttp", "Deleting item with ID: $itemId")
        val response = withContext(Dispatchers.IO) {
            InventoryService.deleteItemById(SecureStorage.getUserId(context).toInt(), itemId)
        }
        return response.body()?.success == true
    }

    suspend fun assignItemToPlayer(
        itemId: Int,
        playerId: Int?,
        campaignId: Int,
        updateTime: Long
    ): Boolean {

        val userId = SecureStorage.getUserId(context).toInt()

        val response = withContext(Dispatchers.IO) {
            InventoryService.addItemToPlayer(
                AddItemToPlayerRequest(
                    userId = userId,
                    itemId = itemId,
                    playerId = playerId,
                    campaignId = campaignId,
                    updateTime = updateTime
                )
            )
        }
        return response.body()?.success == true
    }

    /** Adds a hidden section to the end of an item. Returns true on success. */
    suspend fun addSection(itemId: Int, title: String, body: String, updateTime: Long): Boolean {
        val userId = SecureStorage.getUserId(context).toInt()
        val response = withContext(Dispatchers.IO) {
            InventoryService.addItemSection(AddItemSectionRequest(userId, updateTime, itemId, title, body))
        }
        return response.isSuccessful && response.body()?.success == true
    }

    suspend fun setSectionRevealed(sectionId: Int, isRevealed: Boolean, updateTime: Long): Boolean {
        val userId = SecureStorage.getUserId(context).toInt()
        val response = withContext(Dispatchers.IO) {
            InventoryService.setSectionRevealed(SetSectionRevealedRequest(userId, updateTime, sectionId, isRevealed))
        }
        return response.isSuccessful && response.body()?.success == true
    }

    suspend fun deleteSection(sectionId: Int, updateTime: Long): Boolean {
        val userId = SecureStorage.getUserId(context).toInt()
        val response = withContext(Dispatchers.IO) {
            InventoryService.deleteItemSection(userId, sectionId, updateTime)
        }
        return response.isSuccessful && response.body()?.success == true
    }

    /** DM only: every character in the campaign gets their own copy. Returns null on success, otherwise a message. */
    suspend fun giveItemToCampaign(itemId: Int, campaignId: Int): String? = try {
        val userId = SecureStorage.getUserId(context).toInt()
        val response = withContext(Dispatchers.IO) { InventoryService.giveItemToCampaign(GiveItemToCampaignRequest(userId, campaignId, itemId)) }
        if (response.isSuccessful && response.body()?.success == true) null else response.body()?.message ?: "Couldn't give the item"
    } catch (ex: Exception) {
        "Couldn't reach the server"
    }

    private val userId get() = SecureStorage.getUserId(context).toInt()

    /** Runs a call, returning null on success or a message to show. */
    private suspend fun attempt(failure: String, call: suspend () -> retrofit2.Response<out com.tudorEnterprises.bagofholding.dataModels.responses.BaseResponse>): String? = try {
        val response = withContext(Dispatchers.IO) { call() }
        val body = response.body()
        if (response.isSuccessful && body?.success == true) null else body?.message?.takeIf { it.isNotBlank() } ?: failure
    } catch (ex: Exception) {
        Log.e("InventoryHttp", "$failure: ${ex.message}")
        "Couldn't reach the server"
    }

    /** GM: saves the item's name, text and details. Returns null on success, otherwise a message. */
    suspend fun updateItem(itemId: Int, item: InventoryItem, updateTime: Long): String? = attempt("Couldn't save the item") {
        InventoryService.updateInventoryItem(
            UpdateItemRequest(userId, updateTime, itemId, item.name, item.description, item.detail, item.itemType.value, item.details)
        )
    }

    /** GM: shows players the real name of an unidentified item, or hides it again. */
    suspend fun setNameRevealed(itemId: Int, isRevealed: Boolean, updateTime: Long): String? = attempt("Couldn't change the name") {
        InventoryService.setNameRevealed(SetNameRevealedRequest(userId, updateTime, itemId, isRevealed))
    }

    /** Uses one charge. Returns the charges left, or null if it failed. */
    suspend fun useCharge(itemId: Int, updateTime: Long): Int? = chargeCall { InventoryService.useCharge(ItemChargeRequest(userId, updateTime, itemId)) }

    /** GM: fills the item's charges back up. Returns the charges, or null if it failed. */
    suspend fun refillCharges(itemId: Int, updateTime: Long): Int? = chargeCall { InventoryService.refillCharges(ItemChargeRequest(userId, updateTime, itemId)) }

    private suspend fun chargeCall(call: suspend () -> retrofit2.Response<com.tudorEnterprises.bagofholding.dataModels.responses.ItemChargeResponse>): Int? = try {
        val response = withContext(Dispatchers.IO) { call() }
        response.body()?.takeIf { response.isSuccessful && it.success }?.charges
    } catch (ex: Exception) {
        null
    }

    /** Player: hands an item they hold to another character in the same campaign. */
    suspend fun giveItemToCharacter(itemId: Int, toCharacterId: Int, updateTime: Long): String? = attempt("Couldn't give the item away") {
        InventoryService.giveItemToCharacter(GiveItemToCharacterRequest(userId, updateTime, itemId, toCharacterId))
    }

    /** The GM's item library, or null if it couldn't be loaded. */
    suspend fun getLibrary(): List<LibraryItemResponse>? = try {
        val response = withContext(Dispatchers.IO) { InventoryService.getLibrary(userId) }
        response.body()?.takeIf { response.isSuccessful && it.success }?.let { it.items ?: emptyList() }
    } catch (ex: Exception) {
        null
    }

    /** GM: copies a library item into a campaign. Returns null on success, otherwise a message. */
    suspend fun addLibraryItemToCampaign(libraryItemId: Int, campaignId: Int): String? = try {
        val response = withContext(Dispatchers.IO) {
            InventoryService.addLibraryItemToCampaign(AddLibraryItemToCampaignRequest(userId, java.time.Instant.now().epochSecond, libraryItemId, campaignId))
        }
        if (response.isSuccessful && (response.body()?.itemId ?: 0) != 0) null else response.body()?.message ?: "Couldn't add the item"
    } catch (ex: Exception) {
        "Couldn't reach the server"
    }
}
