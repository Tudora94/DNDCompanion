package com.tudorEnterprises.bagofholding.objects

import com.tudorEnterprises.bagofholding.dataModels.responses.SessionSummary
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class SessionHistoryTest {
    private val utc = ZoneOffset.UTC
    // 2026-11-28 19:00 UTC
    private val start = 1_795_892_400_000L

    @Test
    fun titleDropsTheSessionPrefix() {
        assertEquals("Into the crypt", SessionHistory.title("Session 6: Into the crypt", 6, "Crypt of the Ashen Saint"))
        assertEquals("Into the crypt", SessionHistory.title("Session 6 · Into the crypt", 6, "Crypt of the Ashen Saint"))
        assertEquals("Into the crypt", SessionHistory.title("Into the crypt", 6, "Crypt of the Ashen Saint"))
    }

    @Test
    fun titleFallsBackToTheNumber() {
        assertEquals("Session 6", SessionHistory.title("", 6, "Crypt"))
        assertEquals("Session 6", SessionHistory.title(null, 6, "Crypt"))
        // The recap draft's default title is "Session 6: <campaign>".
        assertEquals("Session 6", SessionHistory.title("Session 6: Crypt", 6, "Crypt"))
    }

    @Test
    fun durations() {
        assertEquals("3 h 40 m", SessionHistory.duration(start, start + (3 * 60 + 40) * 60_000L))
        assertEquals("1 h 05 m", SessionHistory.duration(start, start + 65 * 60_000L))
        assertEquals("55 m", SessionHistory.duration(start, start + 55 * 60_000L))
        assertEquals("", SessionHistory.duration(0, start))
        assertEquals("", SessionHistory.duration(start, 0))
    }

    @Test
    fun metaLine() {
        val s = SessionSummary(1, 6, start, start + 220 * 60_000L, "x", combats = 2, lootGold = 340)
        assertEquals("Nov 28 · 3 h 40 m · 2 combats · 340 gp loot", SessionHistory.meta(s, utc))
        assertEquals("Nov 28 · 2 h 55 m · no combat", SessionHistory.meta(s.copy(endedTime = start + 175 * 60_000L, combats = 0, lootGold = 0), utc))
        assertEquals("Nov 28 · 4 h 10 m · 1 combat", SessionHistory.meta(s.copy(endedTime = start + 250 * 60_000L, combats = 1, lootGold = 0), utc))
    }

    @Test
    fun wonOnlyWhenEveryMonsterIsDefeated() {
        assertTrue(SessionHistory.won("3 of 3 monsters defeated"))
        assertTrue(SessionHistory.won("1 of 1 monster defeated"))
        assertFalse(SessionHistory.won("2 of 3 monsters defeated"))
        assertFalse(SessionHistory.won("No monsters"))
    }
}
