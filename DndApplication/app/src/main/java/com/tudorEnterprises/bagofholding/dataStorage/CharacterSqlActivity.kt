package com.tudorEnterprises.bagofholding.dataStorage

import android.content.Context
import android.util.Log
import androidx.room.Room
import com.tudorEnterprises.bagofholding.dataModels.CharacterSheet
import com.tudorEnterprises.bagofholding.dataModels.responses.Player
import com.tudorEnterprises.bagofholding.dataStorage.tables.toData
import com.tudorEnterprises.bagofholding.dataStorage.tables.toSheet
import com.tudorEnterprises.bagofholding.dataStorage.databases.CharacterDatabase
import com.tudorEnterprises.bagofholding.dataStorage.tables.CharacterNameData
import com.tudorEnterprises.bagofholding.objects.SecureStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class CharacterSqlActivity(context: Context) {

    private val db = Room.databaseBuilder(
        context,
        CharacterDatabase::class.java,
        "character_database"
    )
        .fallbackToDestructiveMigration(true)
        .build()

    private val loggedInUser = SecureStorage.getUserId(context)

    suspend fun insertCharacterData(characterName: String, syncCharacterId: Int, updateTime: Long) {
        withContext(Dispatchers.IO) {
            try {
                db.characterDao.insertCharacter(
                    CharacterNameData(
                        characterName = characterName,
                        syncCharacterId = syncCharacterId,
                        userId = loggedInUser.toInt(),
                        updateTime = updateTime
                    )
                )
                Log.d(this::class.java.simpleName, "character saved successfully with id $syncCharacterId")
            } catch (ex: Exception) {
                Log.d(this::class.java.simpleName, "character save failed with exception: $ex")
            }
        }
    }

    fun getAllCharacters() : Flow<List<CharacterNameData>> {
        return db.characterDao.getAllCharacters(loggedInUser)
    }
    fun getCharacterByIdFlow(characterId: Int) : Flow<CharacterNameData> {
        return db.characterDao.getCharacterByIdFlow(characterId)
    }
    suspend fun deleteCharacterById(id: Int) {
        db.characterDao.deleteCharacterById(id)
    }
    suspend fun getCharacterById(characterId: Int) : CharacterNameData? {
        return db.characterDao.getCharacterById(characterId)
    }
    suspend fun upsertCharacter(characterData: Player) {
        var campName: String? = characterData.campaignName
        if(characterData.campaignId != null && characterData.campaignName == null) {
            val existingEntry = db.characterDao.getCharacterById(characterId = characterData.id)
            if(existingEntry != null) {
                campName = existingEntry.campaignName
            }
        }
        db.characterDao.upsertCharacter(CharacterNameData(characterName = characterData.name, syncCharacterId = characterData.id, userId = loggedInUser.toInt(), updateTime = characterData.updateTime, campaignId = characterData.campaignId, campaignName = campName))
    }

    fun getSheetFlow(characterId: Int): Flow<CharacterSheet?> =
        db.characterDao.getSheetFlow(characterId).map { it?.toSheet() }

    suspend fun getSheet(characterId: Int): CharacterSheet? = withContext(Dispatchers.IO) {
        db.characterDao.getSheet(characterId)?.toSheet()
    }

    suspend fun saveSheet(sheet: CharacterSheet) = withContext(Dispatchers.IO) {
        db.characterDao.upsertSheet(sheet.toData())
    }
}
