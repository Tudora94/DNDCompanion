package com.tudorEnterprises.bagofholding.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.tudorEnterprises.bagofholding.constants.STANDARD_CONDITIONS
import com.tudorEnterprises.bagofholding.dataModels.CharacterSheet
import com.tudorEnterprises.bagofholding.dataStorage.CharacterSqlActivity
import com.tudorEnterprises.bagofholding.networking.CharacterHttp
import com.tudorEnterprises.bagofholding.objects.CharacterMath
import com.tudorEnterprises.bagofholding.ui.navigation.GetAppBarTopLoggedIn
import com.tudorEnterprises.bagofholding.ui.navigation.GetBottomAppBar
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant

/**
 * A character's sheet. The owning player can edit it ([canEdit]); the DM of the character's campaign sees it read-only.
 * The sheet is cached locally so it still shows when offline, and refreshed from the server every 5 seconds.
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
    val scope = rememberCoroutineScope()

    DndApplicationTheme {
        val cached by characterSql.getSheetFlow(characterId).collectAsStateWithLifecycle(initialValue = null)
        val sheet = cached ?: CharacterSheet(characterId = characterId)

        // Non-null while the player is editing; holds the draft so background refreshes don't overwrite it.
        var draft by remember { mutableStateOf<CharacterSheet?>(null) }
        var message by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(characterId) {
            while (true) {
                refreshSheet(context, characterSql, characterId)
                delay(5000)
            }
        }

        // The update time is kept strictly increasing so refreshes always pick up the newest save.
        fun save(updated: CharacterSheet, onSaved: () -> Unit = {}) {
            scope.launch {
                val updateTime = maxOf(Instant.now().epochSecond, updated.updateTime + 1)
                val saved = updated.copy(updateTime = updateTime, exists = true)
                val error = CharacterHttp(context).saveCharacterSheet(saved, updateTime)
                if (error == null) {
                    characterSql.saveSheet(saved)
                    message = null
                    onSaved()
                } else {
                    message = error
                    refreshSheet(context, characterSql, characterId) // undo any optimistic change
                }
            }
        }

        // HP buttons update the screen straight away (so quick taps add up) and then save.
        fun adjustHp(delta: Int) {
            scope.launch {
                val current = characterSql.getSheet(characterId) ?: sheet
                val updated = current.withHpChange(delta)
                characterSql.saveSheet(updated)
                save(updated)
            }
        }

        Scaffold(
            topBar = { GetAppBarTopLoggedIn(navController) },
            bottomBar = { GetBottomAppBar() }
        ) { innerPadding ->
            val editing = draft
            Column(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
                if (editing == null) {
                    CharacterSheetView(
                        sheet = sheet,
                        characterName = characterName,
                        canEdit = canEdit,
                        message = message,
                        onEdit = { draft = sheet; message = null },
                        onAdjustHp = { delta -> adjustHp(delta) }
                    )
                } else {
                    CharacterSheetEditor(
                        draft = editing,
                        message = message,
                        onChange = { draft = it },
                        onCancel = { draft = null; message = null },
                        onSave = { save(editing) { draft = null } }
                    )
                }
            }
        }
    }
}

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
    if (local == null || local.updateTime != fromServer.updateTime || local.exists != fromServer.exists) {
        sql.saveSheet(fromServer)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CharacterSheetView(
    sheet: CharacterSheet,
    characterName: String,
    canEdit: Boolean,
    message: String?,
    onEdit: () -> Unit,
    onAdjustHp: (Int) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(characterName, style = MaterialTheme.typography.headlineMedium)
                    val summary = listOf(sheet.race, sheet.className).filter { it.isNotBlank() }.joinToString(" ")
                    Text("Level ${sheet.level} $summary".trim(), style = MaterialTheme.typography.bodyLarge)
                }
                if (canEdit) {
                    ElevatedButton(onClick = onEdit) { Text("Edit") }
                }
            }
        }
        if (message != null) {
            item { Text(message, color = MaterialTheme.colorScheme.error) }
        }
        if (!sheet.exists) {
            item {
                Text(
                    if (canEdit) "No sheet filled in yet. Tap Edit to add your stats."
                    else "This player hasn't filled in their sheet yet.",
                    fontStyle = FontStyle.Italic
                )
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Hit points", style = MaterialTheme.typography.labelLarge)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (canEdit) {
                            OutlinedButton(onClick = { onAdjustHp(-1) }) { Text("−") }
                        }
                        Text(
                            "${sheet.currentHp} / ${sheet.maxHp}",
                            style = MaterialTheme.typography.displaySmall,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        if (canEdit) {
                            OutlinedButton(onClick = { onAdjustHp(1) }) { Text("+") }
                        }
                    }
                    if (sheet.tempHp > 0) {
                        Text("+${sheet.tempHp} temporary", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatBox("AC", sheet.armorClass.toString(), Modifier.weight(1f))
                StatBox("Speed", "${sheet.speed} ft", Modifier.weight(1f))
                StatBox("Proficiency", CharacterMath.formatModifier(CharacterMath.proficiencyBonus(sheet.level)), Modifier.weight(1f))
            }
        }
        item {
            val abilities = sheet.abilities()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                abilities.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (name, score) ->
                            StatBox(
                                label = name.take(3).uppercase(),
                                value = CharacterMath.formatModifier(CharacterMath.abilityModifier(score)),
                                detail = score.toString(),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
        item {
            Column {
                Text("Conditions", style = MaterialTheme.typography.labelLarge)
                val conditions = sheet.conditions.orEmpty()
                if (conditions.isEmpty()) {
                    Text("None", style = MaterialTheme.typography.bodyMedium)
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        conditions.forEach { AssistChip(onClick = {}, label = { Text(it) }) }
                    }
                }
            }
        }
        item {
            Column {
                Text("Gold", style = MaterialTheme.typography.labelLarge)
                Text("${sheet.gold} gp", style = MaterialTheme.typography.bodyLarge)
            }
        }
        item {
            Column(modifier = Modifier.padding(bottom = 16.dp)) {
                Text("Notes", style = MaterialTheme.typography.labelLarge)
                Text(sheet.notes.orEmpty().ifBlank { "None" }, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun StatBox(label: String, value: String, modifier: Modifier = Modifier, detail: String? = null) {
    Card(modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(value, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun CharacterSheet.abilities() = listOf(
    "Strength" to strength, "Dexterity" to dexterity, "Constitution" to constitution,
    "Intelligence" to intelligence, "Wisdom" to wisdom, "Charisma" to charisma
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CharacterSheetEditor(
    draft: CharacterSheet,
    message: String?,
    onChange: (CharacterSheet) -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text("Edit character sheet", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp))
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = draft.className,
                    onValueChange = { if (it.length <= 100) onChange(draft.copy(className = it)) },
                    label = { Text("Class") },
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = draft.race,
                    onValueChange = { if (it.length <= 100) onChange(draft.copy(race = it)) },
                    label = { Text("Race") },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Level", draft.level, Modifier.weight(1f)) { onChange(draft.copy(level = it)) }
                NumberField("AC", draft.armorClass, Modifier.weight(1f)) { onChange(draft.copy(armorClass = it)) }
                NumberField("Speed", draft.speed, Modifier.weight(1f)) { onChange(draft.copy(speed = it)) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Current HP", draft.currentHp, Modifier.weight(1f)) { onChange(draft.copy(currentHp = it)) }
                NumberField("Max HP", draft.maxHp, Modifier.weight(1f)) { onChange(draft.copy(maxHp = it)) }
                NumberField("Temp HP", draft.tempHp, Modifier.weight(1f)) { onChange(draft.copy(tempHp = it)) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("STR", draft.strength, Modifier.weight(1f)) { onChange(draft.copy(strength = it)) }
                NumberField("DEX", draft.dexterity, Modifier.weight(1f)) { onChange(draft.copy(dexterity = it)) }
                NumberField("CON", draft.constitution, Modifier.weight(1f)) { onChange(draft.copy(constitution = it)) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("INT", draft.intelligence, Modifier.weight(1f)) { onChange(draft.copy(intelligence = it)) }
                NumberField("WIS", draft.wisdom, Modifier.weight(1f)) { onChange(draft.copy(wisdom = it)) }
                NumberField("CHA", draft.charisma, Modifier.weight(1f)) { onChange(draft.copy(charisma = it)) }
            }
        }
        item {
            NumberField("Gold (gp)", draft.gold, Modifier.fillMaxWidth()) { onChange(draft.copy(gold = it)) }
        }
        item {
            Text("Conditions", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val selected = draft.conditions.orEmpty()
                STANDARD_CONDITIONS.forEach { condition ->
                    FilterChip(
                        selected = condition in selected,
                        onClick = {
                            onChange(draft.copy(conditions = if (condition in selected) selected - condition else selected + condition))
                        },
                        label = { Text(condition) }
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = draft.notes.orEmpty(),
                onValueChange = { onChange(draft.copy(notes = it)) },
                label = { Text("Notes") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (message != null) {
            item { Text(message, color = MaterialTheme.colorScheme.error) }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 16.dp)) {
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("Cancel") }
                ElevatedButton(onClick = onSave, modifier = Modifier.weight(1f)) { Text("Save") }
            }
        }
    }
}

/** A whole-number field. Clearing it gives 0; the server rejects values outside the allowed range with a message. */
@Composable
private fun NumberField(label: String, value: Int, modifier: Modifier, onValue: (Int) -> Unit) {
    OutlinedTextField(
        value = value.toString(),
        onValueChange = { text ->
            val digits = text.filter { it.isDigit() }.take(4)
            onValue(digits.toIntOrNull() ?: 0)
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier
    )
}

private val previewSheet = CharacterSheet(
    characterId = 1, className = "Bard", race = "Half Elf", level = 3, maxHp = 20, currentHp = 12, tempHp = 3,
    armorClass = 14, speed = 30, strength = 8, dexterity = 14, constitution = 12, intelligence = 10, wisdom = 13,
    charisma = 17, gold = 42, conditions = listOf("Poisoned"), notes = "Owes Bob 5gp", exists = true
)

@Preview(showBackground = true, name = "Character sheet - player")
@Composable
internal fun CharacterSheetPlayerPreview() {
    DndApplicationTheme {
        CharacterSheetView(previewSheet, "Svalbard the Mighty", canEdit = true, message = null, onEdit = {}, onAdjustHp = {})
    }
}

@Preview(showBackground = true, name = "Character sheet - editing")
@Composable
internal fun CharacterSheetEditorPreview() {
    DndApplicationTheme {
        CharacterSheetEditor(previewSheet, message = null, onChange = {}, onCancel = {}, onSave = {})
    }
}
