package com.tudorEnterprises.bagofholding.objects

import com.tudorEnterprises.bagofholding.constants.LIVE_POLL_MS
import com.tudorEnterprises.bagofholding.constants.LIVE_SLOW_POLL_MS

/** What the server's "changed" message carries (#138): which campaign, and what changed ("live" for the live session). */
data class LiveChange(val campaignId: Int = 0, val what: String? = null)

/** Pure rules behind [com.tudorEnterprises.bagofholding.networking.LiveUpdates], kept apart so they can be unit tested. */
object LiveUpdatesLogic {
    /** The hub's path under the API's base address. */
    const val HUB_PATH = "hubs/live"

    /** The hub's address for an API base address such as "https://host/DndServer/" (with or without the last slash). */
    fun hubUrl(apiBaseUrl: String): String = apiBaseUrl.trimEnd('/') + "/" + HUB_PATH

    /** How long a live screen waits before polling again: slowly while notifications are connected, as before otherwise. */
    fun pollDelayMs(connected: Boolean): Long = if (connected) LIVE_SLOW_POLL_MS else LIVE_POLL_MS

    /** How long to wait before reconnecting after [failures] failed attempts in a row: 2s, 5s, 10s, then every 30s. */
    fun reconnectDelayMs(failures: Int): Long = when {
        failures <= 0 -> 2_000L
        failures == 1 -> 5_000L
        failures == 2 -> 10_000L
        else -> 30_000L
    }
}

/**
 * Which campaigns the app's screens are listening to, counted, since two screens can be open for the same campaign
 * while one replaces the other. Not thread-safe; the caller locks.
 */
class CampaignSubscriptions {
    private val counts = mutableMapOf<Int, Int>()

    /** Adds a listener. True when it's the first for that campaign, so the app should join the campaign's group. */
    fun add(campaignId: Int): Boolean {
        val n = (counts[campaignId] ?: 0) + 1
        counts[campaignId] = n
        return n == 1
    }

    /** Removes a listener. True when it was the last for that campaign, so the app can leave the group. */
    fun remove(campaignId: Int): Boolean {
        val n = counts[campaignId] ?: return false
        return if (n <= 1) {
            counts.remove(campaignId)
            true
        } else {
            counts[campaignId] = n - 1
            false
        }
    }

    /** The campaigns with at least one listener, to join again after reconnecting. */
    fun campaigns(): Set<Int> = counts.keys.toSet()

    fun isEmpty(): Boolean = counts.isEmpty()
}
