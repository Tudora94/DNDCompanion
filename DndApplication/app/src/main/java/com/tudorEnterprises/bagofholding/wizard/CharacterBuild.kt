package com.tudorEnterprises.bagofholding.wizard

/*
 * Every choice made in the character creation wizard. Sent to the server as the character's build
 * (POST api/Player/CreateCharacterFromBuild) and stored there as JSON (CharacterBuild.BuildJson), so field names
 * are part of the API: see docs/rules-data.md before renaming one. Every field has a default so Gson can read
 * a partial or older build.
 */
data class CharacterBuild(
    val rulesVersion: String = DEFAULT_RULES_VERSION,

    // Step 1: class
    val classKey: String = "",
    val classSkills: List<String> = emptyList(),
    val classTools: List<String> = emptyList(),
    val weaponMasteries: List<String> = emptyList(),
    /** Class option key (e.g. "divine-order", "fighting-style") to the chosen option keys. */
    val classOptions: Map<String, List<String>> = emptyMap(),
    /** Starting equipment package: "A", "B" (or "C" for Fighter). */
    val classEquipment: String = "",

    // Step 2: background
    val backgroundKey: String = "",
    /** Only for the custom background. */
    val customBackground: CustomBackground? = null,
    /** A tool the background lets you choose (Soldier's gaming set). Custom backgrounds use customBackground.tool. */
    val backgroundTool: String = "",
    val backgroundEquipment: String = "",
    /** Sub-choices of feats: the background's origin feat and the Human's Versatile feat. */
    val featChoices: List<FeatChoice> = emptyList(),

    // Step 3: species
    val speciesKey: String = "",
    /** Species choice key (e.g. "lineage", "keen-senses", "size") to the chosen option keys. */
    val speciesChoices: Map<String, List<String>> = emptyMap(),

    // Step 4: ability scores
    /** "standard", "pointBuy" or "roll" (the player rolls real dice and types the results in). */
    val abilityMethod: String = METHOD_STANDARD,
    /** Scores before the background boost, by ability key ("str" ... "cha"). */
    val baseScores: Map<String, Int> = emptyMap(),
    /** The background boost: +2/+1 or +1/+1/+1 among the background's three abilities. */
    val abilityBoosts: Map<String, Int> = emptyMap(),

    // Step 5: details
    /** Two standard languages, on top of Common. */
    val languages: List<String> = emptyList(),
    /** Extra languages from the class (Rogue's Thieves' Cant comes with one more of any language). */
    val extraLanguages: List<String> = emptyList(),
    /** Rogue Expertise: skills (already proficient) whose proficiency bonus is doubled. */
    val expertise: List<String> = emptyList(),
    val alignment: String = "",

    // Spells step (#275)
    /** Spell keys chosen, by group (CreatorSpells: "class-cantrips", "class-spells", "wizard-prepared", ...). */
    val spellChoices: Map<String, List<String>> = emptyMap(),
)

data class CustomBackground(
    val abilities: List<String> = emptyList(),
    val featKey: String = "",
    val skills: List<String> = emptyList(),
    val tool: String = "",
)

/** The choices made for one feat. [source] is "background" or "species". */
data class FeatChoice(
    val featKey: String = "",
    val source: String = "",
    val choices: Map<String, List<String>> = emptyMap(),
)

const val METHOD_STANDARD = "standard"
const val METHOD_POINT_BUY = "pointBuy"
const val METHOD_ROLL = "roll"

const val FEAT_SOURCE_BACKGROUND = "background"
const val FEAT_SOURCE_SPECIES = "species"

/** The character sheet fields the wizard fills in (the server's CharacterSheetFields). */
data class WizardSheet(
    val className: String,
    val race: String,
    val level: Int,
    val maxHp: Int,
    val currentHp: Int,
    val armorClass: Int,
    val speed: Int,
    val strength: Int,
    val dexterity: Int,
    val constitution: Int,
    val intelligence: Int,
    val wisdom: Int,
    val charisma: Int,
    val gold: Int,
    val notes: String,
)

data class CreateCharacterFromBuildRequest(
    val userId: Int,
    val updateTime: Long,
    val name: String,
    val roomCode: String?,
    val sheet: WizardSheet,
    val build: CharacterBuild,
    /** The spells the new character starts with (chosen and granted), saved on its sheet. */
    val spells: List<com.tudorEnterprises.bagofholding.dataModels.requests.SpellChoice> = emptyList(),
)

data class CreateCharacterFromBuildResponse(
    val success: Boolean = false,
    val message: String? = null,
    val playerId: Int = 0,
    val joinedCampaign: Boolean = false,
    val campaignId: Int? = null,
    val campaignName: String? = null,
)

/** GET api/Player/GetCharacterBuild: the wizard's choices for a character, if it was made with the wizard. */
data class GetCharacterBuildResponse(
    val success: Boolean = false,
    val exists: Boolean = false,
    val build: StoredCharacterBuild? = null,
)

data class StoredCharacterBuild(
    val rulesVersion: String = "",
    val build: com.google.gson.JsonElement? = null,
)
