package com.tudorEnterprises.bagofholding

import com.google.gson.Gson
import com.tudorEnterprises.bagofholding.constants.LIVE_POLL_MS
import com.tudorEnterprises.bagofholding.constants.LIVE_SLOW_POLL_MS
import com.tudorEnterprises.bagofholding.objects.CampaignSubscriptions
import com.tudorEnterprises.bagofholding.objects.LiveChange
import com.tudorEnterprises.bagofholding.objects.LiveUpdatesLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveUpdatesLogicTest {

    @Test
    fun hubUrlSitsUnderTheApiBaseAddress() {
        assertEquals("https://www.tudor-enterprises.com/DndServer/hubs/live", LiveUpdatesLogic.hubUrl("https://www.tudor-enterprises.com/DndServer/"))
        assertEquals("https://uat.tudor-enterprises.com/DndServer/hubs/live", LiveUpdatesLogic.hubUrl("https://uat.tudor-enterprises.com/DndServer"))
    }

    @Test
    fun pollsSlowlyOnlyWhileConnected() {
        assertEquals(LIVE_SLOW_POLL_MS, LiveUpdatesLogic.pollDelayMs(connected = true))
        assertEquals(LIVE_POLL_MS, LiveUpdatesLogic.pollDelayMs(connected = false))
    }

    @Test
    fun slowPollStaysInsideThePresenceWindow() {
        // The server shows a player as connected if their app fetched in the last 20 seconds (SessionTableSql.OnlineWindowMs).
        assertTrue(LIVE_SLOW_POLL_MS * 2 <= 20_000L)
    }

    @Test
    fun reconnectBacksOffThenSettles() {
        assertEquals(listOf(2_000L, 5_000L, 10_000L, 30_000L, 30_000L), (0..4).map { LiveUpdatesLogic.reconnectDelayMs(it) })
    }

    @Test
    fun joinsOnFirstListenerAndLeavesOnLast() {
        val subs = CampaignSubscriptions()
        assertTrue(subs.add(7))
        assertFalse(subs.add(7)) // a second screen for the same campaign
        assertTrue(subs.add(9))
        assertEquals(setOf(7, 9), subs.campaigns())
        assertFalse(subs.remove(7))
        assertTrue(subs.remove(7))
        assertFalse(subs.remove(7)) // already gone
        assertTrue(subs.remove(9))
        assertTrue(subs.isEmpty())
    }

    @Test
    fun parsesTheServersChangedMessage() {
        val change = Gson().fromJson("""{"campaignId":12,"what":"live"}""", LiveChange::class.java)
        assertEquals(LiveChange(12, "live"), change)
        assertEquals(0, Gson().fromJson("{}", LiveChange::class.java).campaignId)
    }
}
