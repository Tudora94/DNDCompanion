package com.tudorEnterprises.bagofholding.constants

enum class Screen(val route: String) {
    Home("homeScreen"),
    CreateUser("create_user"),
    DmOrPlayer("Dm_Or_Player"),
    DMLanding("DM_Landing"),
    PlayerLanding("Player_Landing"),
    Campaign("Dm_Campaign"),
    CampaignInventory("Campaign_Inventory"),
    InventoryItem("Inventory_Item"),
    CharacterSheet("Character_Sheet"),
    LevelUp("Level_Up"),
    CampaignJournal("Campaign_Journal"),
    LiveSessionDm("Live_Session_Dm"),
    LiveSessionPlayer("Live_Session_Player"),
    PlayerCombat("Player_Combat"),
    Dice("Player_Dice"),
    PreparedEncounters("Prepared_Encounters"),
    Settings("Settings"),
    CharacterWizard("Character_Wizard"),
    GmTools("Gm_Tools"),
    CampaignNpcs("Campaign_Npcs"),
    SessionRecap("Session_Recap"),
}

enum class Buttons(val buttonText: String, val buttonRoute: Screen) {
    CreateNewUser("Register", Screen.CreateUser),
    DungeonMaster("Game Master", Screen.DMLanding),
    Player("Player", Screen.PlayerLanding),
    NewCampaign("Add New Campaign", Screen.DMLanding),
    DmTools("GM Tools", Screen.DMLanding)
}

enum class UserRole(val role: String) {
    DUNGEON_MASTER("Dungeon Master"),
    PLAYER("Player"),
}

/** Matches the server's InventoryItemType values. */
enum class ItemType(val value: Int, val label: String) {
    ITEM(0, "Item"),
    QUEST_ITEM(1, "Quest item"),
    HANDOUT(2, "Handout");

    companion object {
        fun fromValue(value: Int): ItemType = entries.firstOrNull { it.value == value } ?: ITEM
    }
}
/** The standard 5e conditions offered on the character sheet. */
val STANDARD_CONDITIONS = listOf(
    "Blinded", "Charmed", "Deafened", "Exhaustion", "Frightened", "Grappled", "Incapacitated", "Invisible",
    "Paralyzed", "Petrified", "Poisoned", "Prone", "Restrained", "Stunned", "Unconscious"
)

/** Route to a character's sheet; the name is URL-encoded so names with spaces or slashes are safe. */
fun characterSheetRoute(characterId: Int, characterName: String, canEdit: Boolean): String =
    Screen.CharacterSheet.route + "/$characterId/$canEdit?name=" + android.net.Uri.encode(characterName)

/** Route to taking the level the GM awarded [characterId]. */
fun levelUpRoute(characterId: Int, characterName: String): String =
    Screen.LevelUp.route + "/$characterId?name=" + android.net.Uri.encode(characterName)

/** Route to a campaign's journal; the name is URL-encoded. */
fun campaignJournalRoute(campaignId: Int, campaignName: String): String =
    Screen.CampaignJournal.route + "/$campaignId?name=" + android.net.Uri.encode(campaignName)

/** How often the live session screens poll the server when real-time updates aren't connected (the agreed "option A"). */
const val LIVE_POLL_MS = 2000L

/**
 * How often they poll while real-time updates are connected (#138): only a safety net, since the server says when
 * something changes. Must stay well inside the server's 20-second presence window (SessionTableSql.OnlineWindowMs),
 * because each fetch is what shows a player as connected to the GM.
 */
const val LIVE_SLOW_POLL_MS = 10000L

fun liveSessionDmRoute(campaignId: Int): String = Screen.LiveSessionDm.route + "/$campaignId"

fun liveSessionPlayerRoute(campaignId: Int, characterId: Int): String = Screen.LiveSessionPlayer.route + "/$campaignId/$characterId"

/** The player's Combat tab: initiative and the turn order for [characterId] in [campaignId]'s live session. */
fun playerCombatRoute(campaignId: Int, characterId: Int): String = Screen.PlayerCombat.route + "/$campaignId/$characterId"

/** The player's dice tray; the name is shown in its header. */
fun diceRoute(characterId: Int, characterName: String): String = Screen.Dice.route + "/$characterId?name=" + android.net.Uri.encode(characterName)

/** GM tools, opened on a tab ("items", "npcs" or "monsters"); [campaignId] is the campaign new NPCs go in by default. */
/** GM tools. From a live session ([live]), it keeps the session's bottom bar so the GM can get straight back (#220). */
fun gmToolsRoute(tab: String = "items", campaignId: Int = 0, live: Boolean = false): String =
    Screen.GmTools.route + "?tab=$tab&campaignId=$campaignId&live=$live"

/** The saved-state key GM tools sets on the live session's entry to say which tab to show on return. */
const val LIVE_SESSION_TAB_KEY = "liveSessionTab"

/** The GM's summary of one campaign's NPCs. */
fun campaignNpcsRoute(campaignId: Int, campaignName: String): String =
    Screen.CampaignNpcs.route + "/$campaignId?name=" + android.net.Uri.encode(campaignName)

/** A past session's recap, for the GM. */
fun sessionRecapRoute(sessionId: Int): String = Screen.SessionRecap.route + "/$sessionId"

fun preparedEncountersRoute(campaignId: Int, campaignName: String): String =
    Screen.PreparedEncounters.route + "/$campaignId?name=" + android.net.Uri.encode(campaignName)

/** Route to an item's screen (where the DM reveals secret sections and players read revealed ones). */
fun inventoryItemRoute(itemId: Int, userRole: String, campaignId: Int, characterId: Int?): String =
    Screen.InventoryItem.route + "/$itemId/" + android.net.Uri.encode(userRole) +
        "?campaignId=$campaignId" + (characterId?.let { "&characterId=$it" } ?: "")
