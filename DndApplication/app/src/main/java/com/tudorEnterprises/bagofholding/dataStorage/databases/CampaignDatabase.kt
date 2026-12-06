package com.tudorEnterprises.bagofholding.dataStorage.databases

import androidx.room.Database
import androidx.room.RoomDatabase
import com.tudorEnterprises.bagofholding.dataStorage.tables.CampaignNameData
import com.tudorEnterprises.bagofholding.dataStorage.interfaces.CampaignDao

@Database(entities = [CampaignNameData:: class], version = 7)
abstract class CampaignDatabase : RoomDatabase() {
    abstract val campaignDao: CampaignDao
}