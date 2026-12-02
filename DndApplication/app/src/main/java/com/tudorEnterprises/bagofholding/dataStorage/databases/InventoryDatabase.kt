package com.tudorEnterprises.bagofholding.dataStorage.databases

import androidx.room.Database
import androidx.room.RoomDatabase
import com.tudorEnterprises.bagofholding.dataStorage.interfaces.InventoryDao
import com.tudorEnterprises.bagofholding.dataStorage.tables.InventoryItemData


@Database(entities = [InventoryItemData:: class], version = 2)
abstract class InventoryDatabase : RoomDatabase() {
    abstract val inventoryDao: InventoryDao
}