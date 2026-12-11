package com.tudorEnterprises.bagofholding.networking

import com.tudorEnterprises.bagofholding.dataModels.LevelUpRequest
import com.tudorEnterprises.bagofholding.dataModels.LevelUpResponse
import com.tudorEnterprises.bagofholding.dataModels.LevelUpResult
import android.content.Context
import android.util.Log
import com.tudorEnterprises.bagofholding.dataModels.requests.AddPlayerToCampaignRequest
import com.google.gson.Gson
import com.tudorEnterprises.bagofholding.dataModels.CharacterSheet
import com.tudorEnterprises.bagofholding.dataModels.responses.BaseResponse
import com.tudorEnterprises.bagofholding.dataModels.requests.CreateCharacterRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.UpdateCharacterSheetRequest
import com.tudorEnterprises.bagofholding.dataModels.responses.AddPlayerToCampaignResponse
import com.tudorEnterprises.bagofholding.dataModels.responses.GetCharacterResponse
import com.tudorEnterprises.bagofholding.objects.RetroFitHttpCharacterClient
import com.tudorEnterprises.bagofholding.objects.SecureStorage
import com.tudorEnterprises.bagofholding.wizard.CharacterBuild
import com.tudorEnterprises.bagofholding.wizard.CreateCharacterFromBuildRequest
import com.tudorEnterprises.bagofholding.wizard.CreateCharacterFromBuildResponse
import com.tudorEnterprises.bagofholding.wizard.WizardSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Response
import java.time.Instant

class CharacterHttp(val context: Context) {
    private val characterService = RetroFitHttpCharacterClient.create(context)

    suspend fun newCharacter(characterName: String, updateTime: Long): Int? {
        val userId = SecureStorage.getUserId(context).toInt()
        val response = withContext(Dispatchers.IO) {
            characterService.createCharacter(
                CreateCharacterRequest(
                    userId,
                    characterName,
                    updateTime
                )
            )
        }

        return if (response.isSuccessful) {
            if (response.body()?.success == true) {
                response.body()?.playerId
            } else {
                null
            }
        } else {
            null
        }
    }

    /**
     * Creates a character from the creation wizard. Returns the server's response (check success), or a failed
     * response with a message saying why if the request didn't go through.
     */
    suspend fun createCharacterFromBuild(
        name: String,
        roomCode: String?,
        sheet: WizardSheet,
        build: CharacterBuild,
        updateTime: Long,
        spells: List<com.tudorEnterprises.bagofholding.dataModels.requests.SpellChoice> = emptyList(),
    ): CreateCharacterFromBuildResponse {
        return try {
            val request = CreateCharacterFromBuildRequest(
                userId = SecureStorage.getUserId(context).toInt(),
                updateTime = updateTime,
                name = name.trim(),
                roomCode = roomCode?.trim()?.takeIf { it.isNotEmpty() },
                sheet = sheet,
                build = build,
                spells = spells,
            )
            val response = withContext(Dispatchers.IO) { characterService.createCharacterFromBuild(request) }
            val body = response.body()
            if (response.isSuccessful && body != null) {
                body
            } else {
                // The server explains validation failures in the body, e.g. "Give your character a name"
                val message = try {
                    Gson().fromJson(response.errorBody()?.string(), CreateCharacterFromBuildResponse::class.java)?.message
                } catch (ex: Exception) {
                    null
                }
                CreateCharacterFromBuildResponse(message = message?.takeIf { it.isNotBlank() } ?: "Couldn't create the character")
            }
        } catch (ex: Exception) {
            Log.d(this::class.java.simpleName, "createCharacterFromBuild failed with exception: $ex")
            CreateCharacterFromBuildResponse(message = "Couldn't reach the server. Check your connection and try again.")
        }
    }

    suspend fun deleteCharacter(characterId: Int): Boolean {
        //TODO pass in updateTime, to ensure item is updated correctly
        Log.d(this::class.java.simpleName, "character sent for deletion $characterId")
        val response = withContext(Dispatchers.IO) {
            characterService.deleteCharacterById(
                SecureStorage.getUserId(context).toInt(),
                characterId,
                Instant.now().epochSecond
            )
        }
        return response.body()?.success == true
    }

    suspend fun getCharacters(): GetCharacterResponse? {
        var response: Response<GetCharacterResponse> = Response.success(
            GetCharacterResponse(
                success = false,
                players = emptyList()
            )
        )
        try {
            response = withContext(Dispatchers.IO) {
                characterService.getCharactersForUser(SecureStorage.getUserId(context).toInt())
            }

        } catch (ex: Exception) {
            Log.d(this::class.java.simpleName, "getCharacters failed with exception: $ex")
        }
        return response.body()
    }

    suspend fun addCharacterToCampaign(updateTime: Long, characterId: Int, roomCode: String) : AddPlayerToCampaignResponse? {
        val request = AddPlayerToCampaignRequest(userId = SecureStorage.getUserId(context).toInt(), updateTime = updateTime, characterId = characterId, roomCode = roomCode)

        val response = withContext(Dispatchers.IO) {
            characterService.addCharacterToCampaign(request)
        }
        if (response.isSuccessful && response.body() != null){
            return response.body()
        }
        return AddPlayerToCampaignResponse()
    }

    /** The character's sheet from the server, or null if it couldn't be fetched (offline, no access, ...). */
    suspend fun getCharacterSheet(characterId: Int): CharacterSheet? {
        return try {
            val response = withContext(Dispatchers.IO) {
                characterService.getCharacterSheet(SecureStorage.getUserId(context).toInt(), characterId)
            }
            if (response.isSuccessful && response.body()?.success == true) response.body()?.sheet else null
        } catch (ex: Exception) {
            Log.d(this::class.java.simpleName, "getCharacterSheet failed with exception: $ex")
            null
        }
    }

    /**
     * Saves the sheet. Returns null on success, otherwise a message saying why it failed. [spellSlotsUsed] is sent only
     * by a long rest (all zeros); otherwise the spent slots on the server stay as they are.
     */
    suspend fun saveCharacterSheet(sheet: CharacterSheet, updateTime: Long, spellSlotsUsed: List<Int>? = null): String? {
        return try {
            val request = UpdateCharacterSheetRequest.from(sheet, SecureStorage.getUserId(context).toInt(), updateTime, spellSlotsUsed)
            val response = withContext(Dispatchers.IO) { characterService.updateCharacterSheet(request) }
            if (response.isSuccessful && response.body()?.success == true) {
                null
            } else {
                // The server explains validation failures (e.g. "Level must be between 1 and 20") in the body
                val error = response.errorBody()?.string()
                val errorMessage = try {
                    Gson().fromJson(error, BaseResponse::class.java)?.message
                } catch (ex: Exception) {
                    null
                }
                errorMessage?.takeIf { it.isNotBlank() }
                    ?: response.body()?.message
                    ?: "Couldn't save the character sheet"
            }
        } catch (ex: Exception) {
            Log.d(this::class.java.simpleName, "saveCharacterSheet failed with exception: $ex")
            "Couldn't reach the server"
        }
    }

    /** Sets how many spell slots of [level] are spent. Returns null on success, otherwise what went wrong. */
    suspend fun setSpellSlotsUsed(characterId: Int, level: Int, used: Int): String? = try {
        val request = com.tudorEnterprises.bagofholding.dataModels.requests.SetSpellSlotsUsedRequest(
            SecureStorage.getUserId(context).toInt(), characterId, level, used)
        val response = withContext(Dispatchers.IO) { characterService.setSpellSlotsUsed(request) }
        if (response.isSuccessful && response.body()?.success == true) null
        else (try { Gson().fromJson(response.errorBody()?.string(), BaseResponse::class.java)?.message } catch (ex: Exception) { null })
            ?.takeIf { it.isNotBlank() } ?: "Couldn't save the spell slots"
    } catch (ex: Exception) {
        Log.d(this::class.java.simpleName, "setSpellSlotsUsed failed with exception: $ex")
        "Couldn't reach the server"
    }

    /** Replaces the character's spells (#136). Returns null on success, otherwise what went wrong. */
    suspend fun setCharacterSpells(characterId: Int, spells: List<com.tudorEnterprises.bagofholding.dataModels.CharacterSpell>): String? = try {
        val request = com.tudorEnterprises.bagofholding.dataModels.requests.SetCharacterSpellsRequest(
            SecureStorage.getUserId(context).toInt(), characterId,
            spells.map { com.tudorEnterprises.bagofholding.dataModels.requests.SpellChoice(it.key, it.prepared) })
        val response = withContext(Dispatchers.IO) { characterService.setCharacterSpells(request) }
        if (response.isSuccessful && response.body()?.success == true) null
        else (try { Gson().fromJson(response.errorBody()?.string(), BaseResponse::class.java)?.message } catch (ex: Exception) { null })
            ?.takeIf { it.isNotBlank() } ?: "Couldn't save the spells"
    } catch (ex: Exception) {
        Log.d(this::class.java.simpleName, "setCharacterSpells failed with exception: $ex")
        "Couldn't reach the server"
    }

    /**
     * The character's proficiencies from the creation wizard (saves, skills and expertise as SheetLogic keys), or
     * null if it wasn't made with the wizard or they couldn't be worked out (offline, rules not loaded).
     */
    suspend fun getBuildProficiencies(characterId: Int): Set<String>? {
        return try {
            val response = withContext(Dispatchers.IO) {
                characterService.getCharacterBuild(SecureStorage.getUserId(context).toInt(), characterId)
            }
            val stored = response.body()?.takeIf { response.isSuccessful && it.success && it.exists }?.build ?: return null
            val build = Gson().fromJson(stored.build ?: return null, CharacterBuild::class.java) ?: return null
            val rules = (com.tudorEnterprises.bagofholding.wizard.RulesRepository(context).load(build.rulesVersion)
                as? com.tudorEnterprises.bagofholding.wizard.RulesLoad.Loaded)?.rules ?: return null
            val summary = com.tudorEnterprises.bagofholding.wizard.WizardLogic.summarize(rules, build)
            com.tudorEnterprises.bagofholding.objects.SheetLogic.fromBuild(summary.saves, summary.skills, summary.expertise)
        } catch (ex: Exception) {
            Log.d(this::class.java.simpleName, "getBuildProficiencies failed with exception: $ex")
            null
        }
    }

    /**
     * Takes the level the GM awarded. Returns the new values, or the message to show when it didn't work (for
     * example the sheet changed meanwhile, or the GM hasn't awarded a level).
     */
    suspend fun levelUp(
        characterId: Int, hpMethod: String, hpRoll: Int, increases: Map<String, Int>, updateTime: Long,
        newSpells: List<com.tudorEnterprises.bagofholding.dataModels.requests.SpellChoice> = emptyList(),
    ): Pair<LevelUpResult?, String?> = try {
        val request = LevelUpRequest(SecureStorage.getUserId(context).toInt(), characterId, updateTime, hpMethod, hpRoll, increases, newSpells)
        val response = withContext(Dispatchers.IO) { characterService.levelUp(request) }
        val body = response.body() ?: response.errorBody()?.string()?.let { runCatching { Gson().fromJson(it, LevelUpResponse::class.java) }.getOrNull() }
        val result = body?.result
        if (response.isSuccessful && body?.success == true && result != null) result to null
        else null to (body?.message?.takeIf { it.isNotBlank() } ?: "Couldn't take the level. Try again.")
    } catch (ex: Exception) {
        Log.d(this::class.java.simpleName, "levelUp failed with exception: $ex")
        null to "Couldn't reach the server. Check your connection and try again."
    }
}
