package com.tudorEnterprises.bagofholding.screenshots

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.tudorEnterprises.bagofholding.objects.PlayerContext
import com.tudorEnterprises.bagofholding.objects.PlayerSeat
import com.tudorEnterprises.bagofholding.objects.SecureStorage
import com.tudorEnterprises.bagofholding.objects.TableStatus
import com.tudorEnterprises.bagofholding.objects.fakeServerForTests
import com.tudorEnterprises.bagofholding.ui.screens.CampaignJournalScreen
import com.tudorEnterprises.bagofholding.ui.screens.CreateUserScreen
import com.tudorEnterprises.bagofholding.ui.screens.DMLandingScreen
import com.tudorEnterprises.bagofholding.ui.screens.DmOrPlayerScreen
import com.tudorEnterprises.bagofholding.ui.screens.GetCampaignBaseScreen
import com.tudorEnterprises.bagofholding.ui.screens.GetCampaignInventoryScreen
import com.tudorEnterprises.bagofholding.ui.screens.GetCharacterBaseScreen
import com.tudorEnterprises.bagofholding.ui.screens.GetInventoryItemScreen
import com.tudorEnterprises.bagofholding.ui.screens.LoginScreen
import com.tudorEnterprises.bagofholding.ui.screens.PlayerLandingScreen
import com.tudorEnterprises.bagofholding.ui.screens.PreparedEncounterList
import com.tudorEnterprises.bagofholding.ui.screens.SettingsScreen
import com.tudorEnterprises.bagofholding.ui.screens.gm.GmToolsScreen
import com.tudorEnterprises.bagofholding.ui.screens.wizard.CharacterWizardScreen
import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlinx.coroutines.runBlocking
import com.tudorEnterprises.bagofholding.dataStorage.CampaignSqlActivity
import com.tudorEnterprises.bagofholding.dataStorage.CharacterSqlActivity
import com.tudorEnterprises.bagofholding.dataStorage.InventorySqlActivity
import com.tudorEnterprises.bagofholding.services.CampaignRefreshService
import com.tudorEnterprises.bagofholding.services.CharacterRefreshService
import com.tudorEnterprises.bagofholding.services.GenericRefreshService

/**
 * Renders every main screen for the canvas audit (#187). The fake server answers a request for ".../Controller/Name"
 * with src/test/resources/screenshots/audit/Controller-Name.json when there is one, and logs every request to
 * build/screenshots/audit/requests.txt. Skipped unless asked for, like [ScreenshotTest].
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w392dp-h848dp-xxhdpi")
class AuditScreenshotTest {
    @get:Rule val compose = createComposeRule()

    @Before
    fun setUp() {
        assumeTrue(System.getProperty("screenshots") == "true")
        SecureStorage.plainForTests = true
        SecureStorage.saveUserId(ApplicationProvider.getApplicationContext(), "1")
        File("build/screenshots/audit").mkdirs()
        fakeServerForTests = Interceptor { chain ->
            val path = chain.request().url().encodedPath()
            val parts = path.split('/').dropWhile { it != "api" }
            val name = parts.getOrNull(1) + "-" + parts.getOrNull(2)
            val body = if (name == "Rules-GetRules") rules() else javaClass.getResource("/screenshots/audit/$name.json")?.readText()
            File("build/screenshots/audit/requests.txt").appendText("${chain.request().method()} $path ${if (body == null) "404" else "200"}\n")
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(if (body == null) 404 else 200).message("")
                .body(ResponseBody.create(MediaType.parse("application/json"), body ?: "{}")).build()
        }
    }

    /** The rules the wizard downloads: the bundled SRD file, as the server sends it. */
    private fun rules(): String = "{\"success\": true, " + javaClass.getResource("/srd-5.2.1-rules.json")!!.readText().trim().removePrefix("{")

    /** Signs in as the sample GM or player the fixtures were made for (tests/e2e data seeded for #187). */
    private fun signIn(userId: Int) = SecureStorage.saveUserId(ApplicationProvider.getApplicationContext(), userId.toString())

    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @After
    fun tearDown() {
        fakeServerForTests = null
        PlayerContext.clear()
    }

    private fun shot(name: String, content: @Composable () -> Unit) {
        File("build/screenshots/audit/requests.txt").appendText("== $name\n")
        compose.setContent(content)
        // Network calls finish on other threads: let the clock run a few times so their results get drawn.
        repeat(4) {
            compose.mainClock.advanceTimeBy(1000)
            compose.waitForIdle()
            Thread.sleep(500)
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/audit/$name.png")
    }

    private fun seat() {
        PlayerContext.open(PlayerSeat(THALIA, "Thalia Brightwood", CAMPAIGN, "Crypt of the Ashen Saint"))
        PlayerContext.tableSeen(TableStatus(false, false))
    }

    @Test fun login() = shot("login") { LoginScreen(rememberNavController()) }
    @Test fun register() = shot("register") { CreateUserScreen(rememberNavController()) }
    @Test fun roleSelect() = shot("role-select") { DmOrPlayerScreen(rememberNavController()) }
    @Test fun characters() { signIn(PLAYER); shot("characters") { PlayerLandingScreen(rememberNavController()) } }
    @Test fun campaigns() { signIn(GM); shot("campaigns") { DMLandingScreen(rememberNavController()) } }
    @Test fun campaign() {
        signIn(GM)
        runBlocking { CampaignRefreshService(context, CampaignSqlActivity(context)).fetchFromServerAndUpdatedDb() }
        shot("campaign") { GetCampaignBaseScreen(rememberNavController(), CAMPAIGN) }
    }
    @Test fun character() {
        signIn(PLAYER)
        runBlocking { CharacterRefreshService(context, CharacterSqlActivity(context)).fetchAndUpdateCharacter() }
        shot("character") { GetCharacterBaseScreen(rememberNavController(), THALIA) }
    }
    @Test fun journal() { signIn(PLAYER); seat(); shot("journal") { CampaignJournalScreen(rememberNavController(), CAMPAIGN, "Crypt of the Ashen Saint") } }
    @Test fun settings() = shot("settings") { SettingsScreen(rememberNavController()) }
    @Test fun gmTools() { signIn(GM); shot("gm-tools") { GmToolsScreen(rememberNavController()) } }
    // The screen's own load doesn't finish under Robolectric, so this draws its list from the same fixture.
    @Test fun prepared() {
        val json = javaClass.getResource("/screenshots/audit/Prep-GetPreparedEncounters.json")!!.readText()
        val encounters = com.google.gson.Gson().fromJson(json, com.tudorEnterprises.bagofholding.dataModels.responses.GetPreparedEncountersResponse::class.java).encounters
        shot("prepared") {
            androidx.compose.foundation.layout.Column {
                com.tudorEnterprises.bagofholding.ui.components.ScreenHeader("Prepared encounters", subtitle = "Crypt of the Ashen Saint", modifier = androidx.compose.ui.Modifier.padding(horizontal = 16.dp), onBack = {})
                PreparedEncounterList(encounters, onEdit = {}, onDelete = {})
            }
        }
    }
    @Test fun inventory() { signIn(GM); shot("inventory") { GetCampaignInventoryScreen(CAMPAIGN, rememberNavController(), "Crypt of the Ashen Saint", "Dungeon Master") } }
    @Test fun item() {
        signIn(GM)
        runBlocking { GenericRefreshService(context).fetchAndUpdateInventoryItems(InventorySqlActivity(context), CAMPAIGN, "Dungeon Master") }
        shot("item") { GetInventoryItemScreen(LANTERN, CAMPAIGN, "Dungeon Master", rememberNavController()) }
    }
    @Test fun wizard() { signIn(PLAYER); shot("wizard") { CharacterWizardScreen(rememberNavController()) } }

    private companion object {
        // The ids in the fixtures.
        const val GM = 5
        const val PLAYER = 6
        const val CAMPAIGN = 3
        const val THALIA = 2
        const val LANTERN = 1
    }
}
