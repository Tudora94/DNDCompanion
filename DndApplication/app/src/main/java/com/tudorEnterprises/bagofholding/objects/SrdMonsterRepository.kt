package com.tudorEnterprises.bagofholding.objects

import android.content.Context
import com.tudorEnterprises.bagofholding.wizard.DEFAULT_RULES_VERSION
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The SRD monsters for the monster search (#134), from `GET api/Rules/GetKind/.../monster` through [SrdKindCache]:
 * a copy is kept in the app's files, so the search works offline once it has been loaded online, and the server is
 * asked only for changes (by revision). Parsed monsters are kept in memory for the rest of the app's run.
 */
object SrdMonsterRepository {
    private val lock = Mutex()
    private var loaded: List<SrdMonster>? = null
    private var checkedOnline = false

    /** The SRD monsters, or an empty list if they've never been downloaded and the server can't be reached. */
    suspend fun load(context: Context, version: String = DEFAULT_RULES_VERSION): List<SrdMonster> = lock.withLock {
        loaded?.takeIf { checkedOnline }?.let { return@withLock it }
        val result = SrdKindCache.load(context, "monster", version)
        checkedOnline = result.checkedOnline
        SrdMonsters.parse(result.entries).also { loaded = it }
    }
}
