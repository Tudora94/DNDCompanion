package com.tudorEnterprises.bagofholding.objects

import com.tudorEnterprises.bagofholding.dataModels.responses.SessionSummary
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** How the campaign page and the recap page write a past session: "Into the crypt", "Nov 28 · 3 h 40 m · 2 combats · 340 gp loot". */
object SessionHistory {
    private val defeated = Regex("""^(\d+) of (\d+) monsters? defeated$""")

    /** A fight the party won: every monster in it defeated, from the server's "3 of 3 monsters defeated". */
    fun won(summary: String): Boolean = defeated.find(summary)?.destructured?.let { (beaten, all) -> beaten == all && all != "0" } ?: false

    private val titlePrefix = Regex("""^\s*Session\s+\d+\s*[:·\-–—]\s*""", RegexOption.IGNORE_CASE)

    /**
     * The recap's title without the "Session 6: " the recap draft starts with, since the number is shown beside it.
     * Falls back to "Session 6" when there's no recap, or the title is only the campaign's name (the draft's default).
     */
    fun title(recapTitle: String?, sessionNumber: Int, campaignName: String): String {
        val trimmed = recapTitle.orEmpty().replace(titlePrefix, "").trim()
        return if (trimmed.isEmpty() || trimmed.equals(campaignName.trim(), ignoreCase = true)) "Session $sessionNumber" else trimmed
    }

    /** "Nov 28", in the phone's time zone. */
    fun shortDate(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMs).atZone(zone).format(DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH))

    /** "3 h 40 m", "55 m"; "" if the times are missing. */
    fun duration(startedMs: Long, endedMs: Long): String {
        if (startedMs <= 0 || endedMs < startedMs) return ""
        val minutes = (endedMs - startedMs) / 60_000
        val h = minutes / 60
        val m = minutes % 60
        return if (h == 0L) "$m m" else "$h h ${m.toString().padStart(2, '0')} m"
    }

    /** "Nov 28 · 3 h 40 m · 2 combats · 340 gp loot", as the canvas lists previous sessions. */
    fun meta(s: SessionSummary, zone: ZoneId = ZoneId.systemDefault()): String = listOfNotNull(
        s.startedTime.takeIf { it > 0 }?.let { shortDate(it, zone) },
        duration(s.startedTime, s.endedTime).takeIf { it.isNotEmpty() },
        when (s.combats) { 0 -> "no combat"; 1 -> "1 combat"; else -> "${s.combats} combats" },
        s.lootGold.takeIf { it > 0 }?.let { "$it gp loot" },
    ).joinToString(" · ")
}
