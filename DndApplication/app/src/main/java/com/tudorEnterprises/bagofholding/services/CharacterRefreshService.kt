package com.tudorEnterprises.bagofholding.services

import android.content.Context
import com.tudorEnterprises.bagofholding.dataStorage.CharacterSqlActivity
import com.tudorEnterprises.bagofholding.dataStorage.tables.CharacterNameData
import com.tudorEnterprises.bagofholding.dataModels.responses.Player
import com.tudorEnterprises.bagofholding.networking.CharacterHttp
import kotlinx.coroutines.flow.first

class CharacterRefreshService(val context: Context, private val dbCalls: CharacterSqlActivity) {
    private val httpCalls = CharacterHttp(context)

    suspend fun fetchAndUpdateCharacter() {
        val characterList = httpCalls.getCharacters()
        if (characterList?.success == true) {
            val localCharacters = dbCalls.getAllCharacters()
            val serverIds = characterList.players.map { it.id}.toSet()

           val charactersToDelete =
               localCharacters.first().filter { it.syncCharacterId !in serverIds }
            if(charactersToDelete.isNotEmpty()) {
                for(character in charactersToDelete) {
                    dbCalls.deleteCharacterById(character.syncCharacterId)
                }
            }

            for(character in characterList.players) {
                val localCharacter = dbCalls.getCharacterById(characterId = character.id)
                var localCharacterUpdateTime: Long = 0
                if(localCharacter != null) {
                    localCharacterUpdateTime = localCharacter.updateTime
                }
                if (needsUpdate(localCharacter, character)) {
                    dbCalls.upsertCharacter(character)
                }
            }
        }
    }

    companion object {
        /**
         * Whether the server's copy of a character should replace the one on the phone: it's newer, or it's in a
         * different campaign. The wizard saves a character locally with the same update time the server gives it when
         * it joins a campaign, so comparing times alone never picked up that campaign (#218).
         */
        fun needsUpdate(local: CharacterNameData?, server: Player): Boolean =
            local == null || server.updateTime > local.updateTime || server.campaignId != local.campaignId
    }
}
