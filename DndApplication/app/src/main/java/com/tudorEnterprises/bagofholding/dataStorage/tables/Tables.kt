package com.tudorEnterprises.bagofholding.dataStorage.tables

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity
data class CampaignNameData (
    @ColumnInfo(name = "campaign_name") val campaignName: String,
    @PrimaryKey @ColumnInfo(name = "sync_Campaign_Id") val syncCampaignId: Int = 0,
    @ColumnInfo(name = "userId") val userId: Int = 0,
    @ColumnInfo(name = "updateTime") val updateTime: Long = 0,
    /** Archived campaigns can't start sessions; they're listed under Archived. */
    @ColumnInfo(name = "archived") val archived: Boolean = false
)

@Entity
data class CharacterNameData (
    @ColumnInfo(name = "character_name") val characterName: String,
    @PrimaryKey @ColumnInfo(name = "sync_Character_Id") val syncCharacterId: Int,
    @ColumnInfo(name = "userId") val userId: Int = 0,
    @ColumnInfo(name = "updateTime") val updateTime: Long = 0,
    @ColumnInfo(name = "campaign_Id") val campaignId: Int? = null,
    @ColumnInfo(name = "campaign_name") val campaignName: String? = ""
)

@Entity
data class CampaignCharactersData (
    @PrimaryKey val id : Int,
    val userId: String,
    val campaignId: Int?,
    val playerId: Int?,
    val characterName: String?,
    val updateTime: Long = 0,
    // Summary of the character's sheet for the DM's party view
    val hasSheet: Boolean = false,
    val className: String? = null,
    val level: Int = 0,
    val currentHp: Int = 0,
    val maxHp: Int = 0,
    val tempHp: Int = 0,
    val armorClass: Int = 0,
    val conditions: String? = null,
    /** The GM has awarded a level that the player hasn't taken yet. */
    val levelUpPending: Boolean = false
)

/** A cached character sheet, stored as the server's JSON (see CharacterSheetStore.kt). */
@Entity
data class CharacterSheetData (
    @PrimaryKey @ColumnInfo(name = "character_id") val characterId: Int,
    @ColumnInfo(name = "sheet_json") val sheetJson: String,
    @ColumnInfo(name = "update_time") val updateTime: Long = 0
)

@Entity
data class InventoryItemData (
    @PrimaryKey val itemId: Int,
    @ColumnInfo(name = "campaign_id") val campaignId: Int,
    @ColumnInfo(name = "character_id") val characterId: Int?,
    @ColumnInfo(name = "item_name") val itemName: String,
    @ColumnInfo(name = "description") val description: String? = null,
    @ColumnInfo(name = "detail") val detail: String? = null,
    @ColumnInfo(name = "update_time") val updateTime: Long = 0,
    @ColumnInfo(name = "item_type") val itemType: Int = 0,
    // The sections this user may see, stored as JSON (see InventorySections.kt)
    @ColumnInfo(name = "sections_json") val sectionsJson: String? = null,
    @ColumnInfo(name = "hidden_section_count") val hiddenSectionCount: Int = 0,
    // The item's details (#176) as JSON; see InventorySections.kt
    @ColumnInfo(name = "details_json") val detailsJson: String? = null,
    @ColumnInfo(name = "library_item_id") val libraryItemId: Int? = null,
)