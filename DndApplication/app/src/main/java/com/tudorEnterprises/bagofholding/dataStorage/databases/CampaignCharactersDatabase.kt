package com.tudorEnterprises.bagofholding.dataStorage.databases

import androidx.room.Database
import androidx.room.RoomDatabase
import com.tudorEnterprises.bagofholding.dataStorage.interfaces.CampaignCharactersDao
import com.tudorEnterprises.bagofholding.dataStorage.tables.CampaignCharactersData

@Database(entities = [CampaignCharactersData:: class], version = 3)
abstract class CampaignCharactersDatabase : RoomDatabase() {
    abstract val campaignCharactersDao: CampaignCharactersDao
}