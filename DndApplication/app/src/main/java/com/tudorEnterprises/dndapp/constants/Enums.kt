package com.tudorEnterprises.dndapp.constants

enum class Screen(val route: String) {
    Home("homeScreen"),
    CreateUser("create_user"),
    DmOrPlayer("Dm_Or_Player"),
    DMLanding("DM_Landing"),
    PlayerLanding("Player_Landing"),
    Campaign("Dm_Campaign"),
    Character("Player_Character"),
    CampaignInventory("Campaign_Inventory"),
    InventoryItem("Inventory_Item"),
}

enum class Buttons(val buttonText: String, val buttonRoute: Screen) {
    CreateNewUser("Register", Screen.CreateUser),
    DungeonMaster("Dungeon Master", Screen.DMLanding),
    Player("Player", Screen.PlayerLanding),
    NewCampaign("Add New Campaign", Screen.DMLanding),
    DmTools("DM Tools", Screen.DMLanding)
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
