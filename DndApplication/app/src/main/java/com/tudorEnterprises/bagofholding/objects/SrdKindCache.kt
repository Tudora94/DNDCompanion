package com.tudorEnterprises.bagofholding.objects

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.tudorEnterprises.bagofholding.wizard.GetRulesResponse
import com.tudorEnterprises.bagofholding.wizard.RulesEntryDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Downloads one reference kind of the rules (`GET api/Rules/GetKind/.../{kind}`, docs/rules-data.md) and keeps a
 * copy in the app's files (`rules-<kind>-<version>.json`), so it works offline once loaded online. The server is
 * asked only for changes, by revision. Used for SRD monsters (#134), conditions and items (#137).
 */
object SrdKindCache {
    private val gson = Gson()

    /** The entries and whether the server answered (so a caller can skip asking again this run). */
    data class Result(val entries: List<RulesEntryDto>, val checkedOnline: Boolean)

    private fun cacheFile(context: Context, kind: String, version: String) = File(context.filesDir, "rules-$kind-$version.json")

    private fun readCache(context: Context, kind: String, version: String): GetRulesResponse? = try {
        cacheFile(context, kind, version).takeIf { it.exists() }?.readText()?.let { gson.fromJson(it, GetRulesResponse::class.java) }
            ?.takeIf { !it.entries.isNullOrEmpty() && !it.revision.isNullOrEmpty() }
    } catch (ex: Exception) {
        Log.d("SrdKindCache", "Ignoring an unreadable $kind cache: $ex")
        null
    }

    /** The [kind]'s entries: fresh, cached, or empty if they've never been downloaded and the server can't be reached. */
    suspend fun load(context: Context, kind: String, version: String): Result = withContext(Dispatchers.IO) {
        val cached = readCache(context, kind, version)
        val fresh = try {
            val response = RetroFitHttpRulesClient.create(context)
                .getKind(SecureStorage.getUserId(context).toInt(), version, kind, cached?.revision)
            if (response.isSuccessful) response.body() else null
        } catch (ex: Exception) {
            Log.d("SrdKindCache", "Couldn't download the SRD $kind entries: $ex")
            null
        }
        val use = when {
            fresh?.success == true && fresh.upToDate && cached != null -> cached
            fresh?.success == true && !fresh.entries.isNullOrEmpty() -> {
                try {
                    cacheFile(context, kind, version).writeText(gson.toJson(fresh))
                } catch (ex: Exception) {
                    Log.d("SrdKindCache", "Couldn't cache the SRD $kind entries: $ex")
                }
                fresh
            }
            else -> cached
        }
        Result(use?.entries.orEmpty(), fresh?.success == true)
    }
}
