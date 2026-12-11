package com.tudorEnterprises.bagofholding.ui.screens.wizard

import com.tudorEnterprises.bagofholding.ui.components.*
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.HeadingStyle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.google.gson.Gson
import com.tudorEnterprises.bagofholding.constants.Screen
import com.tudorEnterprises.bagofholding.objects.PlayerSeat
import com.tudorEnterprises.bagofholding.objects.PlayerContext
import com.tudorEnterprises.bagofholding.constants.characterSheetRoute
import com.tudorEnterprises.bagofholding.dataStorage.CharacterSqlActivity
import com.tudorEnterprises.bagofholding.networking.CharacterHttp
import com.tudorEnterprises.bagofholding.services.CharacterRefreshService
import com.tudorEnterprises.bagofholding.ui.dialogs.CreateCharacterDialog
import com.tudorEnterprises.bagofholding.ui.screens.createNameOnlyCharacter
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import com.tudorEnterprises.bagofholding.wizard.CharacterBuild
import com.tudorEnterprises.bagofholding.wizard.CreatorSpellData
import com.tudorEnterprises.bagofholding.wizard.CreatorSpellRepository
import com.tudorEnterprises.bagofholding.wizard.CreatorSpells
import com.tudorEnterprises.bagofholding.wizard.RulesLoad
import com.tudorEnterprises.bagofholding.wizard.RulesRepository
import com.tudorEnterprises.bagofholding.wizard.WizardLogic
import com.tudorEnterprises.bagofholding.wizard.WizardStep
import kotlinx.coroutines.launch
import java.time.Instant

private val buildSaver = Saver<CharacterBuild, String>(
    save = { Gson().toJson(it) },
    restore = { Gson().fromJson(it, CharacterBuild::class.java) },
)

/**
 * The character creation wizard (#162): six or seven steps (Spells only for characters with spells, #275) covering
 * every level 1 choice in SRD 5.2.1. Creating the
 * character saves it, its sheet and every choice on the server in one go. "Skip, just a name" keeps the old
 * quick path.
 */
@Composable
fun CharacterWizardScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var build by rememberSaveable(stateSaver = buildSaver) { mutableStateOf(CharacterBuild()) }
    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    var name by rememberSaveable { mutableStateOf("") }
    var roomCode by rememberSaveable { mutableStateOf("") }

    var loadAttempt by remember { mutableIntStateOf(0) }
    var load by remember { mutableStateOf<RulesLoad?>(null) }
    var creating by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmLeave by remember { mutableStateOf(false) }
    var showSkip by remember { mutableStateOf(false) }

    LaunchedEffect(loadAttempt) {
        load = null
        load = RulesRepository(context).load(build.rulesVersion)
    }
    // The SRD spells and class tables, for the Spells step: null while loading or if they can't be loaded.
    var spellData by remember { mutableStateOf<CreatorSpellData?>(null) }
    var spellsLoaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        spellData = CreatorSpellRepository.load(context, build.rulesVersion)
        spellsLoaded = true
    }

    val step = WizardStep.entries[stepIndex]
    val steps = WizardStep.steps((load as? RulesLoad.Loaded)?.rules, build)
    val stepPosition = steps.indexOf(step).coerceAtLeast(0)
    val nextStep = steps.getOrNull(stepPosition + 1)
    val previousStep = steps.getOrNull(stepPosition - 1)
    val started = build != CharacterBuild() || name.isNotBlank()

    fun leave() = navController.popBackStack()
    fun close() {
        if (started) confirmLeave = true else leave()
    }
    fun goTo(target: WizardStep) {
        stepIndex = target.ordinal
        error = null
    }

    BackHandler {
        val previous = previousStep
        if (confirmLeave) {
            confirmLeave = false
        } else if (previous != null) {
            goTo(previous)
        } else {
            close()
        }
    }

    fun create(rules: com.tudorEnterprises.bagofholding.wizard.RulesBook) {
        creating = true
        error = null
        scope.launch {
            val updateTime = Instant.now().epochSecond
            val result = CharacterHttp(context).createCharacterFromBuild(
                name = name,
                roomCode = roomCode,
                sheet = WizardLogic.sheet(rules, build),
                build = build,
                updateTime = updateTime,
                spells = CreatorSpells.toSave(rules, build, spellData),
            )
            if (result.success && result.playerId != 0) {
                val sql = CharacterSqlActivity(context)
                sql.insertCharacterData(name.trim(), result.playerId, updateTime)
                if (result.joinedCampaign) CharacterRefreshService(context, sql).fetchAndUpdateCharacter()
                val made = sql.getCharacterById(result.playerId)
                PlayerContext.open(PlayerSeat(result.playerId, name.trim(), made?.campaignId, made?.campaignName))
                navController.navigate(characterSheetRoute(result.playerId, name.trim(), canEdit = true)) {
                    popUpTo(Screen.CharacterWizard.route) { inclusive = true }
                }
            } else {
                creating = false
                error = result.message ?: "Couldn't create the character"
            }
        }
    }

    DndApplicationTheme {
        Column(
            Modifier
                .fillMaxSize()
                .background(AppColors.Background)
                .safeDrawingPadding()
        ) {
            // Top: close, skip, progress and title
            Column(Modifier.padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    IconButton(onClick = { close() }) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = AppColors.Text)
                    }
                    Spacer(Modifier.weight(1f))
                    if (step == WizardStep.CLASS) {
                        TextButton(onClick = { showSkip = true }) {
                            Text("Skip, just a name", color = AppColors.Gold)
                        }
                    }
                }
                StepProgress(stepPosition, steps.size)
                Text(
                    "NEW CHARACTER · STEP ${stepPosition + 1} OF ${steps.size}",
                    color = AppColors.Muted, fontSize = 12.sp, letterSpacing = 1.5.sp,
                    modifier = Modifier.padding(top = 14.dp),
                )
                Text(step.title.uppercase(), style = HeadingStyle.copy(fontSize = 24.sp), modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
            }

            // Middle: the step
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (val l = load) {
                    null -> CircularProgressIndicator(color = AppColors.Gold, modifier = Modifier.align(Alignment.Center))
                    is RulesLoad.Failed -> Column(
                        Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        BodyText(l.message)
                        Button(onClick = { loadAttempt++ }, colors = goldButtonColors()) { Text("Try again") }
                        TextButton(onClick = { showSkip = true }) { Text("Skip, just a name", color = AppColors.Gold) }
                    }
                    is RulesLoad.Loaded -> {
                        val scroll = rememberScrollState()
                        LaunchedEffect(stepIndex) { scroll.scrollTo(0) }
                        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 4.dp)) {
                            if (l.offline) MutedText("Offline: using the rules saved on this phone.", Modifier.padding(bottom = 8.dp))
                            val onBuild: (CharacterBuild) -> Unit = { build = it }
                            when (step) {
                                WizardStep.CLASS -> ClassStep(l.rules, build, onBuild)
                                WizardStep.BACKGROUND -> BackgroundStep(l.rules, build, onBuild)
                                WizardStep.SPECIES -> SpeciesStep(l.rules, build, onBuild)
                                WizardStep.ABILITIES -> AbilitiesStep(l.rules, build, onBuild)
                                WizardStep.DETAILS -> DetailsStep(l.rules, build, name, roomCode, { name = it }, { roomCode = it }, onBuild)
                                WizardStep.SPELLS -> SpellsStep(l.rules, build, spellData, spellsLoaded, onBuild)
                                WizardStep.REVIEW -> ReviewStep(l.rules, build, name, WizardLogic.openChoices(l.rules, build, name, spellData), ::goTo, CreatorSpells.toSave(l.rules, build, spellData), spellData)
                            }
                            error?.let { Text(it, color = AppColors.Warning, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp)) }
                            Spacer(Modifier.height(24.dp))
                        }
                    }
                }
            }

            // Bottom: back and next / create
            val rules = (load as? RulesLoad.Loaded)?.rules
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = { previousStep?.let { goTo(it) } ?: close() },
                    border = BorderStroke(1.dp, AppColors.Border),
                    modifier = Modifier.weight(1f).height(52.dp),
                    enabled = !creating,
                ) { Text("Back", color = AppColors.Text) }
                val next = nextStep
                if (next != null) {
                    Button(
                        onClick = { goTo(next) },
                        enabled = rules != null,
                        colors = goldButtonColors(),
                        modifier = Modifier.weight(2f).height(52.dp),
                    ) { Text("Next: ${next.label}") }
                } else {
                    val ready = rules != null && spellsLoaded && WizardLogic.openChoices(rules, build, name, spellData).isEmpty()
                    Button(
                        onClick = { rules?.let { create(it) } },
                        enabled = ready && !creating,
                        colors = goldButtonColors(),
                        modifier = Modifier.weight(2f).height(52.dp),
                    ) {
                        if (creating) CircularProgressIndicator(color = AppColors.OnGold, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        else Text("Create character")
                    }
                }
            }
        }

        if (confirmLeave) {
            AlertDialog(
                onDismissRequest = { confirmLeave = false },
                title = { Text("Leave without saving?") },
                text = { Text("Your choices so far won't be kept.") },
                confirmButton = { TextButton(onClick = { confirmLeave = false; leave() }) { Text("Leave") } },
                dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Keep going") } },
            )
        }
        if (showSkip) {
            CreateCharacterDialog(
                onDismiss = { showSkip = false },
                onConfirm = { entered ->
                    showSkip = false
                    if (entered.isNotBlank()) {
                        createNameOnlyCharacter(entered.trim(), context, CharacterSqlActivity(context))
                        leave()
                    }
                },
            )
        }
    }
}
