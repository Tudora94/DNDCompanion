package com.tudorEnterprises.bagofholding.screenshots

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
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
import com.tudorEnterprises.bagofholding.objects.PlayerContext
import com.tudorEnterprises.bagofholding.objects.PlayerSeat
import com.tudorEnterprises.bagofholding.objects.TableStatus
import com.tudorEnterprises.bagofholding.ui.screens.RollResultsPreview
import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody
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
            val path = chain.request().url().encodedPath()
            val file = answers.entries.firstOrNull { path.contains(it.key) }?.value
            // A session start time of 0 in a fixture means "42 minutes ago", so the header's clock reads 0:42.
            val body = file?.let { javaClass.getResource("/screenshots/$it")!!.readText() }
                ?.replace("\"startedTime\": 0", "\"startedTime\": ${System.currentTimeMillis() - 42 * 60_000}")
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(if (body == null) 404 else 200).message("")
                .body(ResponseBody.create(MediaType.parse("application/json"), body ?: "{}")).build()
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
    private fun sheet(name: String, tab: String?) {
        answers["GetCharacterSheet"] = "sheet-thalia.json"
        answers["GetPlayerItems"] = "sheet-items.json"
        runBlocking {
            CharacterSqlActivity(ApplicationProvider.getApplicationContext())
                .upsertCharacter(Player(id = 11, campaignId = 3, name = "Thalia Brightwood", updateTime = 1, campaignName = "Crypt of the Ashen Saint"))
        }
        screen(name, "Hit Dice", before = {
            if (tab != null) compose.onAllNodesWithText(tab)[0].performClick()
            compose.waitUntil(5000) { compose.onAllNodes(hasText("Quarterstaff", substring = true)).fetchSemanticsNodes().isNotEmpty() || tab == "Notes" }
        }) { CharacterSheetScreen(rememberNavController(), 11, "Thalia Brightwood", canEdit = true) }
    }

    @Test
    fun sheetActions() = sheet("sheet-actions", null)

    @Test
    fun sheetGear() = sheet("sheet-gear", "Gear")

    @Test
    fun sheetNotes() = sheet("sheet-notes", "Notes")
}
