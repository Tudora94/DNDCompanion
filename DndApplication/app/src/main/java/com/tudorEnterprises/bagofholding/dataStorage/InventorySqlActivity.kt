package com.tudorEnterprises.bagofholding.dataStorage

import android.content.Context
import android.util.Log
import androidx.room.Room
import com.tudorEnterprises.bagofholding.constants.UserRole
import com.tudorEnterprises.bagofholding.dataStorage.databases.InventoryDatabase
import com.tudorEnterprises.bagofholding.dataModels.responses.ItemSectionResponse
import com.tudorEnterprises.bagofholding.dataStorage.tables.InventoryItemData
import com.tudorEnterprises.bagofholding.dataStorage.tables.sectionsToJson
import com.tudorEnterprises.bagofholding.dataStorage.tables.detailsToJson
import com.tudorEnterprises.bagofholding.dataModels.ItemDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class InventorySqlActivity(context: Context) {

    private val db = Room.databaseBuilder(
        context,
        InventoryDatabase::class.java,
        "inventory_database"
    )
        .fallbackToDestructiveMigration(true)
        .build()

    suspend fun checkAndInsertInventoryItem(
        campaignInt: Int,
        itemName: String,
        description: String,
        detail: String,
        itemId: Int,
        updateTime: Long,
        characterId: Int? = null,
        itemType: Int = 0,
        sections: List<ItemSectionResponse>? = null,
        hiddenSectionCount: Int = 0,
        details: ItemDetails? = null,
        libraryItemId: Int? = null,
    ) {

        withContext(Dispatchers.IO) {

            try {
                if(validateInventoryItemExists(itemId, updateTime)) {
                    Log.d(this::class.java.simpleName, "Inventory item with id $itemId already exists with the same update time.")
                    return@withContext
                }
                db.inventoryDao.insertInventoryItem(
                    InventoryItemData(
                        itemId = itemId,
                        campaignId = campaignInt,
                        characterId = characterId, //defaults to null when created by DM, but will have a value when created by player screen
                        itemName = itemName,
                        description = description,
                        detail = detail,
                        updateTime = updateTime,
                        itemType = itemType,
                        sectionsJson = sectionsToJson(sections),
                        hiddenSectionCount = hiddenSectionCount,
                        detailsJson = detailsToJson(details),
                        libraryItemId = libraryItemId,
                    )
                )
                Log.d(this::class.java.simpleName, "Inventory item saved successfully with id $itemId")
            } catch (ex: Exception) {
                Log.d(this::class.java.simpleName, "Inventory save failed with exception: $ex")
            }
        }
    }

    fun getInventoryItemsById(id: Int, userRole: String, playerCampaignId: Int? = null) : Flow<List<InventoryItemData>> {
        Log.d(this::class.java.simpleName, "user role is $userRole matching with ${UserRole.DUNGEON_MASTER.role}")

        return if(userRole == UserRole.DUNGEON_MASTER.role) {
            db.inventoryDao.getAllItemsByCampaign(id)
        } else {
            db.inventoryDao.getAllItemsByCharacter(id, playerCampaignId)
        }
    }

    fun getInventoryItemById(itemId: Int): Flow<InventoryItemData?> {
        return db.inventoryDao.getItemById(
            itemId = itemId
        )
    }

    /** The item's stored update time, or null if it isn't stored locally. */
    suspend fun getItemUpdateTime(itemId: Int): Long? = withContext(Dispatchers.IO) {
        db.inventoryDao.getItemById(itemId).first()?.updateTime
    }

    private fun validateInventoryItemExists(
        itemId: Int,
        updateTime: Long
    ): Boolean {
        return db.inventoryDao.getItemUpdateTime(
            id = itemId,
        ) == updateTime
    }

    suspend fun deleteItemById(itemId: Int) {
            db.inventoryDao.deleteItemById(itemId)
    }

    suspend fun assignItemToPlayer(itemId: Int, characterId: Int?, campaignId: Int, updateTime: Long)
    {
        db.inventoryDao.assignItemToPlayer(
            itemId = itemId,
            playerId = characterId,
            campaignId = campaignId,
            updateTime = updateTime
        )
    }

}

