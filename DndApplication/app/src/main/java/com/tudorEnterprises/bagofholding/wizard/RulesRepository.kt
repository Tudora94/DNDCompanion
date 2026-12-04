package com.tudorEnterprises.bagofholding.wizard

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.tudorEnterprises.bagofholding.objects.RetroFitHttpRulesClient
import com.tudorEnterprises.bagofholding.objects.SecureStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** What loading the rules gave: the rules (maybe from the cache, if the server couldn't be reached), or why not. */
sealed class RulesLoad {
    data class Loaded(val rules: RulesBook, val offline: Boolean) : RulesLoad()
    data class Failed(val message: String) : RulesLoad()
}

/**
 * Downloads the rules for the creation wizard and keeps a copy in the app's files, so the wizard also works
 * offline once it has been opened online. The server is asked only for changes (by revision), so an unchanged
 * cache costs one small request.
 */
class RulesRepository(private val context: Context) {
    private val gson = Gson()

    private fun cacheFile(version: String) = File(context.filesDir, "rules-$version.json")

    private fun readCache(version: String): GetRulesResponse? = try {
        cacheFile(version).takeIf { it.exists() }?.readText()?.let { gson.fromJson(it, GetRulesResponse::class.java) }
            ?.takeIf { !it.entries.isNullOrEmpty() && !it.revision.isNullOrEmpty() }
    } catch (ex: Exception) {
        Log.d("RulesRepository", "Ignoring an unreadable rules cache: $ex")
        null
    }

    private fun book(version: String, response: GetRulesResponse) =
        RulesBook.fromEntries(version, response.revision ?: "", response.entries ?: emptyList())

    suspend fun load(version: String = DEFAULT_RULES_VERSION): RulesLoad = withContext(Dispatchers.IO) {
        val cached = readCache(version)
        val fresh = try {
            val response = RetroFitHttpRulesClient.create(context)
                .getRules(SecureStorage.getUserId(context).toInt(), version, cached?.revision)
            if (response.isSuccessful) response.body() else null
        } catch (ex: Exception) {
            Log.d("RulesRepository", "Couldn't download the rules: $ex")
            null
        }

        when {
            fresh?.success == true && fresh.upToDate && cached != null -> RulesLoad.Loaded(book(version, cached), offline = false)
            fresh?.success == true && !fresh.entries.isNullOrEmpty() -> {
                try {
                    cacheFile(version).writeText(gson.toJson(fresh))
                } catch (ex: Exception) {
                    Log.d("RulesRepository", "Couldn't cache the rules: $ex")
                }
                RulesLoad.Loaded(book(version, fresh), offline = false)
            }
            cached != null -> RulesLoad.Loaded(book(version, cached), offline = true)
            else -> RulesLoad.Failed("Couldn't load the rules. Check your connection and try again.")
        }
    }
}
