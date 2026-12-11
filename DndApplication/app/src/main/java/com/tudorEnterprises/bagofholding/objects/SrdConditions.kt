package com.tudorEnterprises.bagofholding.objects

import android.content.Context
import com.tudorEnterprises.bagofholding.wizard.DEFAULT_RULES_VERSION
import com.tudorEnterprises.bagofholding.wizard.RulesEntryDto
import com.tudorEnterprises.bagofholding.wizard.str
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One SRD 5.2.1 condition (`condition` kind, docs/rules-data.md) and its rules text. */
data class SrdCondition(val key: String, val name: String, val description: String)

/** The conditions' rules text, for tapping a condition anywhere it's shown (#137). */
object SrdConditions {
    fun parse(entries: List<RulesEntryDto>?): List<SrdCondition> = entries.orEmpty()
        .filter { it.kind.isNullOrEmpty() || it.kind == "condition" }
        .sortedBy { it.sortOrder ?: 0 }
        .mapNotNull { e ->
            val key = e.key?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val name = e.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            SrdCondition(key, name, e.data?.str("description").orEmpty())
        }

    /**
     * The SRD condition a name on a character means, ignoring case and anything in brackets ("Exhaustion (2)").
     * Null for a condition the SRD doesn't have, such as "Blessed".
     */
    fun find(all: List<SrdCondition>, name: String): SrdCondition? {
        val plain = name.substringBefore('(').trim()
        if (plain.isEmpty()) return null
        return all.firstOrNull { it.name.equals(plain, ignoreCase = true) || it.key.equals(plain, ignoreCase = true) }
    }
}

/** The SRD conditions, downloaded once a run and cached for offline use ([SrdKindCache]). */
object SrdConditionRepository {
    private val lock = Mutex()
    private var loaded: List<SrdCondition>? = null
    private var checkedOnline = false

    /** The conditions, or an empty list if they've never been downloaded and the server can't be reached. */
    suspend fun load(context: Context, version: String = DEFAULT_RULES_VERSION): List<SrdCondition> = lock.withLock {
        loaded?.takeIf { checkedOnline }?.let { return@withLock it }
        val result = SrdKindCache.load(context, "condition", version)
        checkedOnline = result.checkedOnline
        SrdConditions.parse(result.entries).also { loaded = it }
    }
}

/**
 * The SRD's rules text, which keeps its `**bold**` markdown and line breaks (docs/rules-data.md), as paragraphs of
 * plain and bold runs. Blank lines are dropped and each line's surrounding spaces trimmed.
 */
object RulesText {
    data class Run(val text: String, val bold: Boolean)

    fun paragraphs(text: String): List<List<Run>> = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.map(::runs)

    /** One line split at its `**` markers; an unclosed marker is kept as plain text. */
    fun runs(line: String): List<Run> {
        val out = mutableListOf<Run>()
        var rest = line
        while (rest.isNotEmpty()) {
            val start = rest.indexOf("**")
            val end = if (start >= 0) rest.indexOf("**", start + 2) else -1
            if (start < 0 || end < 0) {
                out += Run(rest, false)
                break
            }
            if (start > 0) out += Run(rest.substring(0, start), false)
            if (end > start + 2) out += Run(rest.substring(start + 2, end), true)
            rest = rest.substring(end + 2)
        }
        return out
    }
}
