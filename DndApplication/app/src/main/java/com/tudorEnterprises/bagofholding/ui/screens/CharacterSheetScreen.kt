package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.objects.DiceLogic
import com.tudorEnterprises.bagofholding.ui.components.ScreenInsets
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.tudorEnterprises.bagofholding.constants.Screen
import com.tudorEnterprises.bagofholding.constants.UserRole
import com.tudorEnterprises.bagofholding.constants.levelUpRoute
import com.tudorEnterprises.bagofholding.dataModels.CharacterSheet
import com.tudorEnterprises.bagofholding.dataStorage.CharacterSqlActivity
import com.tudorEnterprises.bagofholding.dataStorage.InventorySqlActivity
import com.tudorEnterprises.bagofholding.dataStorage.tables.details
import com.tudorEnterprises.bagofholding.networking.CharacterHttp
import com.tudorEnterprises.bagofholding.objects.PlayerContext
import com.tudorEnterprises.bagofholding.objects.PlayerTab
import com.tudorEnterprises.bagofholding.objects.SheetLogic
import com.tudorEnterprises.bagofholding.services.GenericRefreshService
import com.tudorEnterprises.bagofholding.ui.navigation.PlayerBottomNav
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * A character's sheet, laid out as the design canvas has it: HP and Hit Dice with rests, the core stats, then
 * Actions / Gear / Notes. The owning player can change it ([canEdit]); the GM of the character's campaign sees it
 * read-only. The sheet is cached locally so it still shows when offline, and refreshed from the server every 5 seconds.
 */
@Composable
fun CharacterSheetScreen(
    navController: NavController,
    characterId: Int,
    characterName: String,
    canEdit: Boolean
) {
    val context = LocalContext.current
    val characterSql = remember { CharacterSqlActivity(context) }
    val inventorySql = remember { InventorySqlActivity(context) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    DndApplicationTheme {
        val cached by characterSql.getSheetFlow(characterId).collectAsStateWithLifecycle(initialValue = null)
        val sheet = cached ?: CharacterSheet(characterId = characterId)
        val campaignId by produceState<Int?>(null, characterId) { value = characterSql.getCharacterById(characterId)?.campaignId }
        val buildProfs by produceState<Set<String>?>(null, characterId) { value = CharacterHttp(context).getBuildProficiencies(characterId) }
        val itemsFlow = remember(campaignId) {
            campaignId?.let { inventorySql.getInventoryItemsById(characterId, UserRole.PLAYER.role, it) } ?: flowOf(emptyList())
        }
        val items by itemsFlow.collectAsState(initial = emptyList())

        var tab by remember { mutableStateOf(SheetTab.Actions) }
        var openSheet by remember { mutableStateOf<SheetPopup?>(null) }
        var message by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(characterId, campaignId) {
            while (true) {
                refreshSheet(context, characterSql, characterId)
                // Players fetch the items they hold; the GM's copy comes with the campaign's items.
                if (canEdit && campaignId != null) {
                    GenericRefreshService(context).fetchAndUpdateInventoryItems(inventorySql, characterId, UserRole.PLAYER.role, campaignId)
                }
                delay(5000)
            }
        }

        // The update time is kept strictly increasing so refreshes always pick up the newest save.
        // [slotsUsed] is sent only by a long rest; otherwise the server keeps the spent slots as they are.
        fun save(updated: CharacterSheet, slotsUsed: List<Int>? = null, onSaved: () -> Unit = {}) {
            scope.launch {
                val updateTime = maxOf(Instant.now().epochSecond, updated.updateTime + 1)
                val saved = updated.copy(updateTime = updateTime, exists = true)
                characterSql.saveSheet(saved)
                val error = CharacterHttp(context).saveCharacterSheet(saved, updateTime, slotsUsed)
                if (error == null) {
                    message = null
                    onSaved()
                } else {
                    message = error
                    refreshSheet(context, characterSql, characterId) // undo the optimistic change
                }
            }
        }

        // HP buttons update the screen straight away (so quick taps add up) and then save.
        fun adjustHp(delta: Int) {
            scope.launch {
                val current = characterSql.getSheet(characterId) ?: sheet
                save(current.withHpChange(delta))
            }
        }

        // A slot tap shows straight away, then saves just that level, so a sheet save can't undo it.
        fun setSlots(level: Int, used: Int) {
            scope.launch {
                val current = characterSql.getSheet(characterId) ?: sheet
                characterSql.saveSheet(SheetLogic.withSlotsUsed(current, level, used))
                val error = CharacterHttp(context).setSpellSlotsUsed(characterId, level, used)
                message = error
                refreshSheet(context, characterSql, characterId)
            }
        }

        fun setSpells(spells: List<com.tudorEnterprises.bagofholding.dataModels.CharacterSpell>) {
            scope.launch {
                val current = characterSql.getSheet(characterId) ?: sheet
                characterSql.saveSheet(current.copy(spells = spells))
                message = CharacterHttp(context).setCharacterSpells(characterId, spells)
                refreshSheet(context, characterSql, characterId)
            }
        }

        val profs = SheetLogic.effective(sheet, buildProfs)
        val attacks = items.mapNotNull { SheetLogic.attackFor(sheet, it.itemId, it.itemName, it.details()) }

        Scaffold(
            contentWindowInsets = ScreenInsets,
            bottomBar = { if (canEdit) PlayerBottomNav(navController, PlayerTab.Sheet, characterId = characterId) },
            snackbarHost = { SnackbarHost(snackbar) { ParchmentSnackbar(it) } },
        ) { innerPadding ->
            Column(Modifier.padding(innerPadding).fillMaxSize()) {
                CharacterSheetView(
                    sheet = sheet,
                    characterName = characterName,
                    canEdit = canEdit,
                    profs = profs,
                    attacks = attacks,
                    items = items.map { GearRow(it.itemName, gearMeta(it.details()), it.details().quantity) },
                    emptyGearText = SheetLogic.emptyGearText(inCampaign = campaignId != null, madeInWizard = buildProfs != null),
                    tab = tab,
                    message = message,
                    onTab = { tab = it },
                    onBack = { navController.navigateUp() },
                    onEdit = { openSheet = SheetPopup.Edit; message = null },
                    onAdjustHp = ::adjustHp,
                    onShortRest = { openSheet = SheetPopup.ShortRest },
                    onLongRest = { openSheet = SheetPopup.LongRest },
                    onRoll = { attack, mode ->
                        val roll = DiceLogic.d20(mode, attack.bonus)
                        val note = when (roll.crit) { DiceLogic.Crit.Natural20 -> " · critical hit!"; DiceLogic.Crit.Natural1 -> " · a natural 1"; DiceLogic.Crit.None -> "" }
                        scope.launch {
                            snackbar.currentSnackbarData?.dismiss()
                            snackbar.showSnackbar("${attack.name} to hit: ${roll.summary}$note · damage ${attack.damage}")
                        }
                    },
                    onAddItem = campaignId?.takeIf { canEdit }?.let { camp ->
                        {
                            navController.navigate(
                                Screen.CampaignInventory.route + "/$characterId/$characterName/${UserRole.PLAYER.role}?playerCampaignId=$camp"
                            )
                        }
                    },
                    onAddNote = { openSheet = SheetPopup.Note },
                    onLevelUp = { navController.navigate(levelUpRoute(characterId, characterName)) }
                        .takeIf { canEdit && sheet.exists && sheet.levelUpPending },
                    onSetSlots = (::setSlots).takeIf { canEdit },
                    onSetSpells = (::setSpells).takeIf { canEdit },
                )
            }
        }

        when (openSheet) {
            SheetPopup.Edit -> EditCharacterSheet(
                sheet = sheet,
                buildProfs = buildProfs,
                onDismiss = { openSheet = null },
                onSave = { save(it) { openSheet = null } },
                onDelete = {
                    scope.launch {
                        if (CharacterHttp(context).deleteCharacter(characterId)) {
                            characterSql.deleteCharacterById(characterId)
                            PlayerContext.clear()
                            openSheet = null
                            navController.popBackStack(Screen.PlayerLanding.route, inclusive = false)
                        } else {
                            openSheet = null
                            message = "Couldn't delete the character. Check your connection and try again."
                        }
                    }
                    Unit
                }.takeIf { canEdit },
            )
            SheetPopup.ShortRest -> ShortRestSheet(
                sheet = sheet,
                onDismiss = { openSheet = null },
                onRest = { dice, rolled ->
                    val rested = SheetLogic.shortRest(sheet, dice, rolled)
                    val gain = rested.currentHp - sheet.currentHp
                    save(rested) {
                        openSheet = null
                        scope.launch { snackbar.showSnackbar("Short rest: +$gain HP, $dice Hit ${if (dice == 1) "Die" else "Dice"} spent") }
                    }
                },
            )
            SheetPopup.LongRest -> LongRestSheet(
                spellSlots = SheetLogic.hasSpellSlots(sheet),
                onDismiss = { openSheet = null },
                onRest = {
                    val rested = SheetLogic.longRest(sheet)
                    save(rested, rested.spellSlotsUsed) {
                        openSheet = null
                        scope.launch { snackbar.showSnackbar(if (SheetLogic.hasSpellSlots(sheet)) "Long rest: HP full, every Hit Die and spell slot back" else "Long rest: HP full and every Hit Die back") }
                    }
                },
            )
            SheetPopup.Note -> AddNoteSheet(
                onDismiss = { openSheet = null },
                onSave = { heading, body ->
                    save(sheet.copy(notes = SheetLogic.addNote(sheet.notes, heading, body))) { openSheet = null }
                },
            )
            null -> Unit
        }
    }
}

/** Spells shows only for a class with spell slots. */
internal enum class SheetTab(val label: String) { Actions("Actions"), Spells("Spells"), Gear("Gear"), Notes("Notes") }

private enum class SheetPopup { Edit, ShortRest, LongRest, Note }

/** Heals or damages, clamped to 0..max HP. Damage comes off temporary HP first. */
internal fun CharacterSheet.withHpChange(delta: Int): CharacterSheet {
    if (delta < 0 && tempHp > 0) {
        val absorbed = minOf(tempHp, -delta)
        return copy(tempHp = tempHp - absorbed).withHpChange(delta + absorbed)
    }
    val ceiling = if (maxHp > 0) maxHp else Int.MAX_VALUE
    return copy(currentHp = (currentHp + delta).coerceIn(0, ceiling))
}

private suspend fun refreshSheet(context: Context, sql: CharacterSqlActivity, characterId: Int) {
    val fromServer = CharacterHttp(context).getCharacterSheet(characterId) ?: return
    val local = sql.getSheet(characterId)
    if (local == null || local != fromServer.copy(updateTime = local.updateTime) || local.updateTime != fromServer.updateTime) {
        sql.saveSheet(fromServer)
    }
}
