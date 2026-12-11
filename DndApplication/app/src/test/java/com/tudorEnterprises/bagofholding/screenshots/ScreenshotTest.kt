package com.tudorEnterprises.bagofholding.screenshots

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import com.tudorEnterprises.bagofholding.dataModels.responses.GetCharacterSheetResponse
import com.tudorEnterprises.bagofholding.ui.screens.LevelUpChoices
import com.tudorEnterprises.bagofholding.ui.screens.LevelUpStep
import com.tudorEnterprises.bagofholding.ui.screens.LevelUpView
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.tudorEnterprises.bagofholding.ui.screens.LivePlayerPartsPreview
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollAction
import com.tudorEnterprises.bagofholding.objects.SecureStorage
import com.tudorEnterprises.bagofholding.objects.fakeServerForTests
import com.tudorEnterprises.bagofholding.dataModels.responses.Player
import com.tudorEnterprises.bagofholding.dataStorage.CharacterSqlActivity
import com.tudorEnterprises.bagofholding.ui.screens.CharacterSheetScreen
import com.tudorEnterprises.bagofholding.ui.screens.LiveSessionDmScreen
import com.tudorEnterprises.bagofholding.ui.screens.LiveSessionPlayerScreen
import com.tudorEnterprises.bagofholding.ui.screens.PlayerCombatScreen
import com.tudorEnterprises.bagofholding.ui.screens.DiceScreen
import com.tudorEnterprises.bagofholding.ui.screens.PlayerLandingScreen
import com.tudorEnterprises.bagofholding.ui.screens.CampaignJournalScreen
import com.tudorEnterprises.bagofholding.ui.screens.GetCampaignBaseScreen
import com.tudorEnterprises.bagofholding.ui.screens.SessionRecapScreen
import com.tudorEnterprises.bagofholding.ui.screens.CampaignNpcsScreen
import com.tudorEnterprises.bagofholding.dataStorage.CampaignSqlActivity
import com.tudorEnterprises.bagofholding.dataModels.responses.CreateCampaignResponse
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import com.tudorEnterprises.bagofholding.objects.PlayerContext
import com.tudorEnterprises.bagofholding.objects.PlayerSeat
import com.tudorEnterprises.bagofholding.objects.TableStatus
import com.tudorEnterprises.bagofholding.ui.screens.RollResultsPreview
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the app's screens to PNGs for comparing with the design canvas. Skipped unless asked for:
 * `./gradlew :app:testDebugUnitTest -Pscreenshots --tests '*ScreenshotTest*'` writes them to app/build/screenshots/.
 * Screens get their data from a fake server answering with the JSON files in src/test/resources/screenshots/,
 * so nothing goes over the network.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w392dp-h848dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()

    /** Request path fragment to the fixture file it answers with. */
    private val answers = mutableMapOf<String, String>()

    @Before
    fun setUp() {
        assumeTrue(System.getProperty("screenshots") == "true")
        SecureStorage.plainForTests = true
        SecureStorage.saveUserId(ApplicationProvider.getApplicationContext(), "1")
        fakeServerForTests = Interceptor { chain ->
            val path = chain.request().url.encodedPath
            val file = answers.entries.firstOrNull { path.contains(it.key) }?.value
            // A session start time of 0 in a fixture means "42 minutes ago", so the header's clock reads 0:42.
            val body = file?.let { javaClass.getResource("/screenshots/$it")!!.readText() }
                ?.replace("\"startedTime\": 0", "\"startedTime\": ${System.currentTimeMillis() - 42 * 60_000}")
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(if (body == null) 404 else 200).message("")
                .body((body ?: "{}").toResponseBody("application/json".toMediaType())).build()
        }
    }

    @After
    fun tearDown() {
        fakeServerForTests = null
        PlayerContext.clear()
    }

    private fun screen(name: String, waitFor: String, before: () -> Unit = {}, content: @Composable () -> Unit) {
        compose.setContent(content)
        compose.waitUntil(5000) { compose.onAllNodes(hasText(waitFor, substring = true)).fetchSemanticsNodes().isNotEmpty() }
        before()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    @Test
    fun rollResults() = screen("roll-results", "Wisdom") { RollResultsPreview() }

    @Test
    fun gmTable() {
        answers["GetLiveSession"] = "live-gm-table.json"
        screen("gm-table", "Thalia") { LiveSessionDmScreen(rememberNavController(), 1) }
    }

    @Test
    fun gmCombat() {
        answers["GetLiveSession"] = "live-gm-combat.json"
        screen("gm-combat", "Thalia", before = {
            compose.onAllNodesWithText("Combat", substring = true)[0].performClick()
        }) { LiveSessionDmScreen(rememberNavController(), 1) }
    }

    @Test
    fun playerSession() {
        seatPlayer()
        answers["GetLiveSession"] = "live-player.json"
        screen("player", "Wisdom") { LiveSessionPlayerScreen(rememberNavController(), 1, 11) }
    }

    /** The rest of the player's page: the party and their items. */
    @Test
    fun playerSessionLower() {
        seatPlayer()
        answers["GetLiveSession"] = "live-player.json"
        screen("player-lower", "Wisdom", before = {
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("YOUR ITEMS"))
        }) { LiveSessionPlayerScreen(rememberNavController(), 1, 11) }
    }

    /** The reconnecting note and a pop-up from the GM, which need a dropped connection or a notice to show. */
    @Test
    fun playerParts() = screen("player-parts", "Got it") { LivePlayerPartsPreview() }

    @Test
    fun gmLoot() {
        answers["GetLiveSession"] = "live-gm-loot.json"
        screen("gm-loot", "Thalia", before = {
            compose.onAllNodesWithText("Loot")[0].performClick()
        }) { LiveSessionDmScreen(rememberNavController(), 1) }
    }

    @Test
    fun gmInitiative() {
        answers["GetLiveSession"] = "live-gm-rolling.json"
        screen("gm-initiative", "Thalia", before = {
            compose.onAllNodesWithText("Combat")[0].performClick()
        }) { LiveSessionDmScreen(rememberNavController(), 1) }
    }

    /** The player's tabs show once they've opened a character in a campaign. */
    private fun seatPlayer(sessionLive: Boolean = true, fighting: Boolean = true) {
        PlayerContext.open(PlayerSeat(11, "Thalia Brightwood", 1, "Crypt of the Ashen Saint"))
        PlayerContext.tableSeen(TableStatus(sessionLive, fighting))
    }

    @Test
    fun playerCombat() {
        seatPlayer()
        answers["GetLiveSession"] = "live-player-combat.json"
        screen("player-combat", "Hooded") { PlayerCombatScreen(rememberNavController(), 1, 11) }
    }

    @Test
    fun playerRollInitiative() {
        seatPlayer()
        answers["GetLiveSession"] = "live-player-rolling.json"
        screen("player-roll-initiative", "Send to the GM") { PlayerCombatScreen(rememberNavController(), 1, 11) }
    }

    @Test
    fun playerWaiting() {
        seatPlayer()
        answers["GetLiveSession"] = "live-player-waiting.json"
        screen("player-waiting", "Waiting") { PlayerCombatScreen(rememberNavController(), 1, 11) }
    }

    @Test
    fun dice() {
        seatPlayer(sessionLive = false, fighting = false)
        screen("dice", "Dice Tray", before = {
            compose.onAllNodesWithText("Roll d20")[0].performClick()
        }) { DiceScreen(rememberNavController(), 11, "Thalia Brightwood") }
    }

    /** The character sheet's three tabs, for a character in a campaign holding a few items. */
    private fun sheet(name: String, tab: String?, after: () -> Unit = {}) {
        answers["GetCharacterSheet"] = "sheet-thalia.json"
        answers["GetPlayerItems"] = "sheet-items.json"
        answers["GetKind"] = "srd-reference-sample.json"
        runBlocking {
            CharacterSqlActivity(ApplicationProvider.getApplicationContext())
                .upsertCharacter(Player(id = 11, campaignId = 3, name = "Thalia Brightwood", updateTime = 1, campaignName = "Crypt of the Ashen Saint"))
        }
        screen(name, "Hit Dice", before = {
            if (tab != null) {
                // The Spells tab shows once the sheet with its slots has loaded.
                compose.waitUntil(5000) { compose.onAllNodesWithText(tab).fetchSemanticsNodes().isNotEmpty() }
                compose.onAllNodesWithText(tab)[0].performClick()
            }
            compose.waitUntil(5000) { compose.onAllNodes(hasText(if (tab == "Spells") "SPELL SLOTS" else "Quarterstaff", substring = true)).fetchSemanticsNodes().isNotEmpty() || tab == "Notes" }
            after()
        }) { CharacterSheetScreen(rememberNavController(), 11, "Thalia Brightwood", canEdit = true) }
    }

    @Test
    fun sheetActions() = sheet("sheet-actions", null)

    @Test
    fun sheetGear() = sheet("sheet-gear", "Gear")

    @Test
    fun sheetNotes() = sheet("sheet-notes", "Notes")

    /** The Spells tab (#135): a Wizard 7's slots, some spent. */
    @Test
    fun sheetSpells() = sheet("sheet-spells", "Spells")

    /** The rest of the Spells tab (#136): the character's spells and Look up a spell, with the Wizard list. */
    @Test
    fun sheetSpellsLower() = sheet("sheet-spells-lower", "Spells") {
        compose.waitUntil(10000) { compose.onAllNodes(hasText("Cantrip · Action", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Wizard spells"))
    }

    /** A spell's sheet (#136), opened from the character's spells. */
    @Test
    fun sheetSpellDetail() = sheet("sheet-spell-detail", "Spells") {
        compose.waitUntil(10000) { compose.onAllNodes(hasText("Cantrip · Action", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Fireball"))
        compose.onAllNodesWithText("Fireball")[0].performClick()
        compose.waitUntil(5000) { compose.onAllNodes(hasText("Rules text from", substring = true)).fetchSemanticsNodes().isNotEmpty() }
    }

    /** A short rest the GM called (#135): Spend Hit Dice, and the spell slots below. */
    @Test
    fun playerShortRest() {
        seatPlayer()
        answers["GetLiveSession"] = "live-player-short-rest.json"
        screen("player-short-rest", "Spend Hit Dice") { LiveSessionPlayerScreen(rememberNavController(), 1, 11) }
    }

    /** The GM's table during a short rest: who has Hit Dice left, and End short rest. */
    @Test
    fun gmShortRest() {
        answers["GetLiveSession"] = "live-gm-short-rest.json"
        screen("gm-short-rest", "End short rest") { LiveSessionDmScreen(rememberNavController(), 1) }
    }

    /** Further down: the picked player's Hit Dice and spell slots, and Spend Hit Dice for them. */
    @Test
    fun gmShortRestPlayer() {
        answers["GetLiveSession"] = "live-gm-short-rest.json"
        screen("gm-short-rest-player", "End short rest", before = {
            compose.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Spend Hit Dice for them"))
        }) { LiveSessionDmScreen(rememberNavController(), 1) }
    }

    /** The Characters list as the canvas has it: three characters, one at a live session. */
    private fun characters(name: String, before: () -> Unit = {}) {
        answers["GetPlayers"] = "players.json"
        answers["GetCharacterSheet/1/11"] = "sheet-thalia.json"
        answers["GetCharacterSheet/1/12"] = "sheet-svalbard.json"
        answers["GetCharacterSheet/1/13"] = "sheet-wren.json"
        answers["GetLiveSession"] = "live-player.json"
        answers["AddPlayerToCampaign"] = "joined.json"
        screen(name, "Session live", before = {
            compose.waitUntil(5000) { compose.onAllNodes(hasText("Halfling Rogue", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            before()
        }) { PlayerLandingScreen(rememberNavController()) }
    }

    @Test
    fun charactersList() = characters("characters")

    @Test
    fun charactersJoin() = characters("characters-join", before = {
        compose.onAllNodesWithText("Enter campaign code")[0].performClick()
        compose.waitForIdle()
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("ASH-7K2")
    })

    @Test
    fun charactersJoined() = characters("characters-joined", before = {
        compose.onAllNodesWithText("Enter campaign code")[0].performClick()
        compose.waitForIdle()
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("ASH-7K2")
        compose.onAllNodesWithText("Join campaign")[0].performClick()
        compose.waitUntil(5000) { compose.onAllNodes(hasText("is now at the table", substring = true)).fetchSemanticsNodes().isNotEmpty() }
    })

    private fun journal(name: String, before: () -> Unit = {}) {
        seatPlayer(sessionLive = false, fighting = false)
        answers["GetJournal"] = "journal.json"
        answers["GetKnownNpcs"] = "known-npcs.json"
        screen(name, "Into the crypt", before = before) { CampaignJournalScreen(rememberNavController(), 1, "Crypt of the Ashen Saint") }
    }

    @Test
    fun journalSessions() = journal("journal")

    @Test
    fun journalNpcs() = journal("journal-npcs", before = {
        compose.onAllNodesWithText("NPCs", substring = true)[0].performClick()
        compose.waitForIdle()
    })

    @Test
    fun journalNew() = journal("journal-new", before = {
        compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("New entry"))[0].performClick()
        compose.waitForIdle()
    })

    @Test
    fun journalDelete() = journal("journal-delete", before = {
        compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Delete Session 5 · The Gilded Stag"))[0].performClick()
        compose.waitForIdle()
    })

    /** The GM's campaign page: invite code, party, the four tiles, Start session 7 and the previous sessions. */
    private fun campaign(name: String, archived: Boolean = false, before: () -> Unit = {}) {
        answers["CampaignNew/GetPlayers"] = "campaign-players.json"
        answers["GetCampaignCode"] = "campaign-code.json"
        answers["GetSessionHistory"] = "session-history.json"
        runBlocking {
            CampaignSqlActivity(ApplicationProvider.getApplicationContext())
                .upsertCampaign(CreateCampaignResponse(1, 1, "Crypt of the Ashen Saint", 1, archived = archived))
        }
        screen(name, "Into the crypt", before = {
            compose.waitUntil(5000) { compose.onAllNodes(hasText("Wren Hollowbrook", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            before()
        }) { GetCampaignBaseScreen(rememberNavController(), 1) }
    }

    @Test
    fun gmCampaign() = campaign("gm-campaign")

    @Test
    fun gmCampaignInvite() = campaign("gm-campaign-invite", before = {
        compose.onAllNodesWithText("Share")[0].performClick()
        compose.waitForIdle()
    })

    @Test
    fun gmCampaignStart() = campaign("gm-campaign-start", before = {
        compose.onAllNodesWithText("Start session 7")[0].performClick()
        compose.waitForIdle()
    })

    @Test
    fun gmCampaignSettings() = campaign("gm-campaign-settings", before = {
        compose.onNodeWithContentDescription("Campaign settings").performClick()
        compose.waitForIdle()
    })

    @Test
    fun gmCampaignRemove() = campaign("gm-campaign-remove", before = {
        compose.onNodeWithContentDescription("Campaign settings").performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText("Remove")[3].performClick()
        compose.waitForIdle()
    })

    @Test
    fun gmCampaignAward() = campaign("gm-campaign-award", before = {
        compose.onAllNodesWithText("Award a level")[0].performClick()
        compose.waitForIdle()
    })

    @Test
    fun gmCampaignArchived() = campaign("gm-campaign-archived", archived = true)

    @Test
    fun sheetLevelReady() {
        answers["GetCharacterSheet"] = "sheet-thalia-levelup.json"
        answers["GetPlayerItems"] = "sheet-items.json"
        screen("sheet-level-ready", "Level 8 is ready") { CharacterSheetScreen(rememberNavController(), 11, "Thalia Brightwood", canEdit = true) }
    }

    private fun levelUp(name: String, step: LevelUpStep, choices: LevelUpChoices = LevelUpChoices(), withSpells: Boolean = false) {
        val gson = com.google.gson.Gson()
        val sheet = gson.fromJson(javaClass.getResource("/screenshots/sheet-thalia-levelup.json")!!.readText(), GetCharacterSheetResponse::class.java).sheet!!
        // Real SRD Wizard spells (cantrips and level 1), and the Wizard's table at levels 7 and 8.
        val spellData = if (!withSpells) null else {
            val entries = gson.fromJson(javaClass.getResource("/screenshots/srd-wizard-level1-spells.json")!!.readText(),
                com.tudorEnterprises.bagofholding.wizard.GetRulesResponse::class.java).entries!!
            fun row(level: Int, prepared: Int, slots: String) = com.tudorEnterprises.bagofholding.wizard.RulesEntryDto("class-level", "wizard-$level", "Wizard $level",
                data = com.google.gson.JsonParser.parseString("""{"class":"wizard","level":$level,"spellcasting":{"cantrips":4,"prepared":$prepared,"slots":$slots}}""").asJsonObject)
            com.tudorEnterprises.bagofholding.objects.LevelUpSpellRepository.Loaded(
                com.tudorEnterprises.bagofholding.objects.SrdSpells.parse(entries.filter { it.kind == "spell" }),
                listOf(row(7, 11, "[4,3,3,1,0,0,0,0,0]"), row(8, 12, "[4,3,3,2,0,0,0,0,0]")),
            )
        }
        screen(name, "Level up to 8") {
            com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme {
                androidx.compose.material3.Scaffold { padding ->
                    LevelUpView(sheet, "Thalia Brightwood", step, choices, busy = false, error = null, modifier = androidx.compose.ui.Modifier.padding(padding), spellData = spellData, onBack = {}, onChoices = {}, onStep = {}, onFinish = {})
                }
            }
        }
    }

    @Test
    fun levelUpHp() = levelUp("level-up-hp", LevelUpStep.HitPoints)

    @Test
    fun levelUpAbilities() = levelUp("level-up-abilities", LevelUpStep.Abilities, LevelUpChoices(increases = mapOf("int" to 1)))

    @Test
    fun levelUpReview() = levelUp("level-up-review", LevelUpStep.Review, LevelUpChoices(average = false, roll = 5, increases = mapOf("int" to 1, "con" to 1)))

    /** The level's new spells (#277): a Wizard 8 adds 2 spells to the spellbook. */
    @Test
    fun levelUpSpells() = levelUp("level-up-spells", LevelUpStep.Spells, LevelUpChoices(increases = mapOf("int" to 2), spells = listOf("detect-magic")), withSpells = true)

    @Test
    fun levelUpSpellsReview() = levelUp("level-up-spells-review", LevelUpStep.Review,
        LevelUpChoices(increases = mapOf("int" to 2), spells = listOf("detect-magic", "sleep")), withSpells = true)

    @Test
    fun sessionRecap() {
        answers["GetSessionRecap"] = "session-recap.json"
        screen("session-recap", "Ghoul ambush") { SessionRecapScreen(rememberNavController(), 106) }
    }

    @Test
    fun campaignNpcs() {
        answers["GetNpcs"] = "gm-npcs.json"
        answers["GetMonsters"] = "gm-monsters.json"
        screen("campaign-npcs", "NPCs") { CampaignNpcsScreen(rememberNavController(), 1, "Crypt of the Ashen Saint") }
    }
    /** A party member's condition tapped on the player's page: its SRD rules text (#137). */
    @Test
    fun playerConditionRules() {
        seatPlayer()
        answers["GetLiveSession"] = "live-player.json"
        answers["GetKind"] = "srd-reference-sample.json"
        screen("player-condition-rules", "Wisdom", before = {
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("YOUR ITEMS"))
            compose.onAllNodesWithText("Poisoned").onLast().performClick()
            compose.waitUntil(10000) { compose.onAllNodes(hasText("Rules text from", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        }) { LiveSessionPlayerScreen(rememberNavController(), 1, 11) }
    }

    /** A condition the SRD doesn't have, and the "What do conditions do?" list, from the GM's condition picker. */
    @Test
    fun conditionRulesAll() {
        answers["GetKind"] = "srd-reference-sample.json"
        screen("condition-rules-all", "Rules text from") {
            com.tudorEnterprises.bagofholding.ui.components.ConditionRulesSheet(listOf("Blessed", "Blinded", "Prone"), onDismiss = {})
        }
    }

    private fun itemForm(name: String, before: () -> Unit) {
        answers["GetKind"] = "srd-reference-sample.json"
        screen(name, "Search the SRD", before = before) {
            com.tudorEnterprises.bagofholding.ui.dialogs.ItemFormSheet(onDismiss = {}, onConfirm = { _, _ -> })
        }
    }

    /** The new item form's SRD search (#137). */
    @Test
    fun itemFormSrdSearch() = itemForm("item-form-srd-search") {
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("heal")
        compose.waitUntil(5000) { compose.onAllNodes(hasText("Potions of Healing")).fetchSemanticsNodes().isNotEmpty() }
    }

    /** The form filled in from a picked SRD item. */
    @Test
    fun itemFormSrdPicked() = itemForm("item-form-srd-picked") {
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("potion of")
        compose.waitUntil(5000) { compose.onAllNodes(hasText("Potion of Healing")).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("Potion of Healing")[0].performClick()
        compose.waitUntil(5000) { compose.onAllNodes(hasText("Filled in from", substring = true)).fetchSemanticsNodes().isNotEmpty() }
    }

    /** The SRD entries of a fixture, as [SrdKindCache] would hand them over. */
    private fun srdEntries(file: String) = com.google.gson.Gson().fromJson(
        javaClass.getResource("/screenshots/$file")!!.readText(), com.tudorEnterprises.bagofholding.wizard.GetRulesResponse::class.java
    ).entries!!

    /** "Browse the SRD" for items (#279), opened on its own: the sheet it opens over isn't in a capture. */
    private fun itemBrowse(name: String, before: () -> Unit) {
        val entries = srdEntries("srd-reference-sample.json")
        val items = com.tudorEnterprises.bagofholding.objects.SrdItems.parse(entries.filter { it.kind == "equipment" }, com.tudorEnterprises.bagofholding.objects.SrdItemKind.Equipment) +
            com.tudorEnterprises.bagofholding.objects.SrdItems.parse(entries.filter { it.kind == "magic-item" }, com.tudorEnterprises.bagofholding.objects.SrdItemKind.MagicItem)
        screen(name, "SRD items. Tap", before = before) {
            com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme {
                com.tudorEnterprises.bagofholding.ui.dialogs.SrdItemBrowseSheet(all = items, onPick = {}, onDismiss = {})
            }
        }
    }

    @Test
    fun itemFormSrdBrowse() = itemBrowse("item-form-srd-browse") {
        compose.onAllNodesWithText("Magic items")[0].performClick()
    }

    @Test
    fun itemFormSrdBrowseOpen() = itemBrowse("item-form-srd-browse-open") {
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("bag")
        compose.waitUntil(5000) { compose.onAllNodes(hasText("Bag of Holding")).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("Bag of Holding")[0].performClick()
        compose.waitUntil(5000) { compose.onAllNodes(hasText("Use this")).fetchSemanticsNodes().isNotEmpty() }
    }

    /** "Browse the SRD" for monsters, opened on its own; the GM has copied the Goblin Warrior. */
    private fun monsterBrowse(name: String, before: () -> Unit) {
        val monsters = com.tudorEnterprises.bagofholding.objects.SrdMonsters.parse(srdEntries("srd-monsters-sample.json"))
        screen(name, "SRD monsters. Tap", before = before) {
            com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme {
                com.tudorEnterprises.bagofholding.ui.dialogs.SrdMonsterBrowseSheet(all = monsters, copied = setOf("goblin-warrior"), onPick = {}, onDismiss = {})
            }
        }
    }

    @Test
    fun monsterFormSrdBrowse() = monsterBrowse("monster-form-srd-browse") {
        compose.onAllNodesWithText("CR 0–1")[0].performClick()
    }

    @Test
    fun monsterFormSrdBrowseOpen() = monsterBrowse("monster-form-srd-browse-open") {
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("owl")
        compose.waitUntil(5000) { compose.onAllNodes(hasText("Owlbear")).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("Owlbear")[0].performClick()
        compose.waitUntil(5000) { compose.onAllNodes(hasText("Use this")).fetchSemanticsNodes().isNotEmpty() }
    }

    /** GM tools' new monster form (#279), with real SRD monsters. */
    private fun monsterForm(name: String, before: () -> Unit) {
        answers["GetKind"] = "srd-monsters-sample.json"
        screen(name, "Search the SRD", before = before) {
            com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme {
                com.tudorEnterprises.bagofholding.ui.screens.gm.MonsterEditor(
                    initial = com.tudorEnterprises.bagofholding.dataModels.Monster(hp = 0), onDismiss = {}, onChanged = {},
                    library = listOf(com.tudorEnterprises.bagofholding.dataModels.Monster(id = 5, name = "Goblin Warrior", hp = 10, srdKey = "goblin-warrior")),
                )
            }
        }
    }

    @Test
    fun monsterFormSrdSearch() = monsterForm("monster-form-srd-search") {
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("gob")
        compose.waitUntil(5000) { compose.onAllNodes(hasText("Goblin Boss")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun monsterFormSrdPicked() = monsterForm("monster-form-srd-picked") {
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("owl")
        compose.waitUntil(5000) { compose.onAllNodes(hasText("Owlbear")).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("Owlbear")[0].performClick()
        compose.waitUntil(5000) { compose.onAllNodes(hasText("Filled in from", substring = true)).fetchSemanticsNodes().isNotEmpty() }
    }

    /** The character creator's Spells step (#275): a High Elf Wizard (Sage), with real SRD Wizard spells. */
    private fun creatorSpells(name: String, picks: Map<String, List<String>>, before: () -> Unit = {}) {
        val gson = com.google.gson.Gson()
        val rulesText = javaClass.classLoader!!.getResource("srd-5.2.1-rules.json")!!.readText()
        val rulesResponse = gson.fromJson(rulesText, com.tudorEnterprises.bagofholding.wizard.GetRulesResponse::class.java)
        val rules = com.tudorEnterprises.bagofholding.wizard.RulesBook.fromEntries(rulesResponse.rulesVersion!!, rulesResponse.revision!!, rulesResponse.entries!!)
        val spellsText = javaClass.getResource("/screenshots/srd-wizard-level1-spells.json")!!.readText()
        val entries = gson.fromJson(spellsText, com.tudorEnterprises.bagofholding.wizard.GetRulesResponse::class.java).entries!!
        val data = com.tudorEnterprises.bagofholding.wizard.CreatorSpellData(
            com.tudorEnterprises.bagofholding.objects.SrdSpells.parse(entries.filter { it.kind == "spell" }),
            com.tudorEnterprises.bagofholding.wizard.CreatorSpells.parseClassLevels(entries.filter { it.kind == "class-level" }),
        )
        val W = com.tudorEnterprises.bagofholding.wizard.WizardLogic
        var b = W.selectClass(com.tudorEnterprises.bagofholding.wizard.CharacterBuild(), rules, "wizard")
        b = W.selectBackground(b, rules, "sage")
        b = W.selectSpecies(b, rules, "elf")
        b = W.setSpeciesChoice(b, rules.speciesByKey("elf")!!.choices.first { it.key == "lineage" }, listOf("high-elf"))
        val start = b.copy(spellChoices = picks)
        screen(name, "Prestidigitation", before = before) {
            com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme {
                var build by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(start) }
                androidx.compose.foundation.layout.Column(
                    androidx.compose.ui.Modifier.fillMaxSize().background(com.tudorEnterprises.bagofholding.ui.theme.AppColors.Background)
                        .verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(16.dp)
                ) {
                    com.tudorEnterprises.bagofholding.ui.screens.wizard.SpellsStep(rules, build, data, true) { build = it }
                }
            }
        }
    }

    @Test
    fun creatorSpellsTop() = creatorSpells("creator-spells", mapOf("class-cantrips" to listOf("fire-bolt", "mage-hand")))

    /** Further down: the spellbook chosen, and which of its spells are prepared. */
    @Test
    fun creatorSpellsPrepared() = creatorSpells(
        "creator-spells-prepared",
        mapOf(
            "class-cantrips" to listOf("fire-bolt", "mage-hand", "light"),
            "class-spells" to listOf("magic-missile", "shield", "sleep", "mage-armor", "detect-magic", "find-familiar"),
            "wizard-prepared" to listOf("magic-missile", "shield"),
        ),
    ) {
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("PREPARED TODAY"))
    }

    /** Reading a spell from the Spells step. */
    @Test
    fun creatorSpellsRead() = creatorSpells("creator-spells-read", emptyMap()) {
        compose.onAllNodesWithText("Read")[1].performClick()
        compose.waitUntil(5000) { compose.onAllNodes(hasText("Rules text from", substring = true)).fetchSemanticsNodes().isNotEmpty() }
    }
}
