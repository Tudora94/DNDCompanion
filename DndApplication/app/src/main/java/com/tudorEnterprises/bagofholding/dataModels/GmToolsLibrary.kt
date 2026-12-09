package com.tudorEnterprises.bagofholding.dataModels

/**
 * Picking NPCs and encounters kept in GM tools from inside a campaign (#238). Adding one puts a fresh copy in the
 * campaign; the original stays in GM tools.
 */

/** True if [campaignId] already has a copy. */
fun List<CampaignCopy>?.has(campaignId: Int): Boolean = orEmpty().any { it.campaignId == campaignId }

/** "Already in this campaign", "In Lost Mine, Frostmaw" or "Not in any campaign yet". */
fun inCampaignsLine(copies: List<CampaignCopy>?, campaignId: Int): String = when {
    copies.has(campaignId) -> "Already in this campaign"
    copies.isNullOrEmpty() -> "Not in any campaign yet"
    else -> "In " + copies.mapNotNull { it.campaignName?.takeIf { n -> n.isNotBlank() } }.distinct().joinToString(", ")
}

/** The GM tools NPC search: a null status or attitude means "All". */
data class NpcLibraryFilter(
    val query: String = "",
    val status: NpcStatus? = null,
    val attitude: NpcAttitude? = null,
    val onlyInCampaign: Boolean = false,
) {
    val hasChips: Boolean get() = status != null || attitude != null || onlyInCampaign
    fun clearedChips(): NpcLibraryFilter = NpcLibraryFilter(query = query)
}

/**
 * The NPCs kept in GM tools that match [filter], for adding to [campaignId]. An attitude filter leaves out NPCs with
 * none set.
 */
fun List<Npc>.gmToolsNpcsFor(campaignId: Int, filter: NpcLibraryFilter): List<Npc> =
    filter { it.campaignId == null }.matchingNpcs(filter.query).filter { n ->
        (filter.status == null || NpcStatus.fromValue(n.status) == filter.status) &&
            (filter.attitude == null || NpcAttitude.fromValue(n.attitude) == filter.attitude) &&
            (!filter.onlyInCampaign || n.inCampaigns.has(campaignId))
    }

/** An NPC's state for the pick list: "Dead · Hostile", or just "Alive". */
fun Npc.stateLine(): String =
    listOfNotNull(NpcStatus.fromValue(status).label, NpcAttitude.fromValue(attitude)?.label).joinToString(" · ")

/** The encounters kept in GM tools whose name or notes contain [query], for adding to [campaignId]. */
fun List<PreparedEncounter>.gmToolsEncountersFor(campaignId: Int, query: String, onlyInCampaign: Boolean): List<PreparedEncounter> {
    val q = query.trim()
    return filter { e ->
        e.campaignId == null &&
            (q.isEmpty() || listOfNotNull(e.name, e.notes).any { it.contains(q, ignoreCase = true) }) &&
            (!onlyInCampaign || e.inCampaigns.has(campaignId))
    }
}
