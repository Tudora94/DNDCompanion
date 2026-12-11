package com.tudorEnterprises.bagofholding.objects

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.tudorEnterprises.bagofholding.wizard.DEFAULT_RULES_VERSION
import com.tudorEnterprises.bagofholding.wizard.GetRulesResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The SRD monsters for the monster search (#134), from `GET api/Rules/GetKind/.../monster`. A copy is kept in the
 * app's files, so the search works offline once it has been loaded online, and the server is asked only for
 * changes (by revision). Parsed monsters are kept in memory for the rest of the app's run.
 */
object SrdMonsterRepository {
    private val gson = Gson()
    private val lock = Mutex()
    private var loaded: List<SrdMonster>? = null
    private var checkedOnline = false

    private fun cacheFile(context: Context, version: String) = File(context.filesDir, "rules-monster-$version.json")

    private fun readCache(context: Context, version: String): GetRulesResponse? = try {
        cacheFile(context, version).takeIf { it.exists() }?.readText()?.let { gson.fromJson(it, GetRulesResponse::class.java) }
            ?.takeIf { !it.entries.isNullOrEmpty() && !it.revision.isNullOrEmpty() }
    } catch (ex: Exception) {
        Log.d("SrdMonsterRepository", "Ignoring an unreadable monster cache: $ex")
        null
    }

    /** The SRD monsters, or an empty list if they've never been downloaded and the server can't be reached. */
    suspend fun load(context: Context, version: String = DEFAULT_RULES_VERSION): List<SrdMonster> = lock.withLock {
        loaded?.takeIf { checkedOnline }?.let { return@withLock it }
        withContext(Dispatchers.IO) {
            val cached = readCache(context, version)
            val fresh = try {
                val response = RetroFitHttpRulesClient.create(context)
                    .getKind(SecureStorage.getUserId(context).toInt(), version, "monster", cached?.revision)
                if (response.isSuccessful) response.body() else null
            } catch (ex: Exception) {
                Log.d("SrdMonsterRepository", "Couldn't download the SRD monsters: $ex")
                null
            }
            val use = when {
                fresh?.success == true && fresh.upToDate && cached != null -> cached
                fresh?.success == true && !fresh.entries.isNullOrEmpty() -> {
                    try {
                        cacheFile(context, version).writeText(gson.toJson(fresh))
                    } catch (ex: Exception) {
                        Log.d("SrdMonsterRepository", "Couldn't cache the SRD monsters: $ex")
                    }
                    fresh
                }
                else -> cached
            }
            checkedOnline = fresh?.success == true
            SrdMonsters.parse(use?.entries).also { loaded = it }
        }
    }
}
