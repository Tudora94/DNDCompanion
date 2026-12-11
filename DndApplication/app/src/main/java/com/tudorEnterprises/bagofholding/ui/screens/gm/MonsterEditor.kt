package com.tudorEnterprises.bagofholding.ui.screens.gm

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.tudorEnterprises.bagofholding.dataModels.Monster
import com.tudorEnterprises.bagofholding.dataModels.MonsterAttack
import com.tudorEnterprises.bagofholding.dataModels.monsterDeleteWarning
import com.tudorEnterprises.bagofholding.dataModels.parseToHit
import com.tudorEnterprises.bagofholding.dataModels.usedInEncounters
import com.tudorEnterprises.bagofholding.networking.GmHttp
import com.tudorEnterprises.bagofholding.objects.SrdMonster
import com.tudorEnterprises.bagofholding.objects.SrdMonsterBrowse
import com.tudorEnterprises.bagofholding.objects.SrdMonsterRepository
import com.tudorEnterprises.bagofholding.objects.SrdMonsters
import com.tudorEnterprises.bagofholding.ui.dialogs.SrdMonsterBrowseSheet
import com.tudorEnterprises.bagofholding.ui.dialogs.SrdSearchSection
import com.tudorEnterprises.bagofholding.ui.dialogs.toRow
import com.tudorEnterprises.bagofholding.ui.components.AppTextField
import com.tudorEnterprises.bagofholding.ui.components.LazyFormSheet
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.SectionHeader
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import kotlinx.coroutines.launch

/** An attack row as typed: to-hit is text so "+4" can be entered. */
private data class AttackDraft(val name: String = "", val toHit: String = "", val damage: String = "")

/**
 * Creates or edits one of the GM's monsters. A new one starts with "Search the SRD" and "Browse the SRD" (#279): picking
 * an SRD monster fills the form in, and it's saved as a copy of that monster ([Monster.srdKey]), as the encounter search
 * does. [library] marks the SRD monsters the GM has already copied.
 */
@Composable
internal fun MonsterEditor(initial: Monster, onDismiss: () -> Unit, onChanged: () -> Unit, library: List<Monster> = emptyList()) {
    val context = LocalContext.current
    val http = remember { GmHttp(context) }
    val scope = rememberCoroutineScope()
    val isNew = initial.id == 0
    var name by remember { mutableStateOf(initial.name) }
    var shownName by remember { mutableStateOf(initial.shownName.orEmpty()) }
    var hp by remember { mutableStateOf(if (initial.hp > 0) initial.hp.toString() else "") }
    var hpDice by remember { mutableStateOf(initial.hpDice.orEmpty()) }
    var ac by remember { mutableStateOf(initial.armorClass.toString()) }
    var init by remember { mutableStateOf(initial.initiativeBonus.toString()) }
    var cr by remember { mutableStateOf(initial.cr.orEmpty()) }
    var abilities by remember { mutableStateOf(initial.abilities.orEmpty()) }
    var attacks by remember {
        mutableStateOf(initial.attacks.orEmpty().map { a -> AttackDraft(a.name, a.toHit?.let { if (it >= 0) "+$it" else "$it" } ?: "", a.damage.orEmpty()) })
    }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var srdKey by remember { mutableStateOf(initial.srdKey) }
    var srdQuery by remember { mutableStateOf("") }
    var srdPicked by remember { mutableStateOf<String?>(null) }
    var browsing by remember { mutableStateOf(false) }
    val inPreview = LocalInspectionMode.current
    val srd by produceState<List<SrdMonster>?>(null) {
        value = if (inPreview) emptyList() else try { SrdMonsterRepository.load(context) } catch (ex: Exception) { emptyList() }
    }
    val copied = remember(library) { library.mapNotNull { it.srdKey?.takeIf(String::isNotBlank) }.toSet() }

    /** Fills the form in from an SRD monster; what was typed before is replaced. */
    fun fillFrom(m: SrdMonster) {
        val copy = SrdMonsters.toLibraryMonster(m)
        name = copy.name; shownName = ""; hp = copy.hp.toString(); hpDice = copy.hpDice.orEmpty(); ac = copy.armorClass.toString()
        init = copy.initiativeBonus.let { if (it >= 0) "+$it" else "$it" }; cr = copy.cr.orEmpty(); abilities = copy.abilities.orEmpty()
        attacks = copy.attacks.orEmpty().map { a -> AttackDraft(a.name, a.toHit?.let { if (it >= 0) "+$it" else "$it" } ?: "", a.damage.orEmpty()) }
        srdKey = m.key; srdPicked = m.name; srdQuery = ""; error = null
    }

    LazyFormSheet(
        title = if (isNew) "New monster" else initial.name,
        onDismiss = onDismiss,
        confirmText = if (busy) "Saving…" else "Save",
        confirmEnabled = !busy && name.isNotBlank(),
        onConfirm = {
            val h = hp.toIntOrNull(); val armour = ac.toIntOrNull(); val bonus = init.removePrefix("+").toIntOrNull()
            val typed = attacks.filter { it.name.isNotBlank() || it.damage.isNotBlank() || it.toHit.isNotBlank() }
            val hits = typed.map { parseToHit(it.toHit) }
            error = when {
                h == null || h !in 1..9999 -> "HP must be between 1 and 9999"
                armour == null || armour !in 0..50 -> "AC must be between 0 and 50"
                bonus == null || bonus !in -10..20 -> "Initiative bonus must be between -10 and +20"
                typed.any { it.name.isBlank() } -> "Give each attack a name"
                hits.any { !it.second } -> "To-hit bonuses are numbers like +4"
                else -> null
            }
            if (error == null) {
                busy = true
                scope.launch {
                    val (_, failed) = http.saveMonster(
                        Monster(
                            id = initial.id, name = name, shownName = shownName, hp = h!!, hpDice = hpDice, armorClass = armour!!, initiativeBonus = bonus!!,
                            cr = cr, abilities = abilities, attacks = typed.mapIndexed { i, a -> MonsterAttack(a.name, hits[i].first, a.damage) },
                            srdKey = srdKey,
                        )
                    )
                    busy = false
                    if (failed == null) { onChanged(); onDismiss() } else error = failed
                }
            }
        },
    ) {
        if (isNew) {
            item {
                val loaded = srd
                val (matches, more) = if (loaded.isNullOrEmpty()) emptyList<SrdMonster>() to false else SrdMonsterBrowse.search(loaded, srdQuery)
                SrdSearchSection(
                    what = "monsters", loaded = loaded?.isNotEmpty(), query = srdQuery, onQuery = { srdQuery = it },
                    matches = matches.map { it.toRow(copied) }, more = more, picked = srdPicked,
                    onPick = { key -> matches.firstOrNull { it.key == key }?.let(::fillFrom) },
                    onBrowse = { browsing = true },
                )
            }
        }
        item { AppTextField(name, { if (it.length <= 90) name = it }, "Name") }
        item {
            Column {
                AppTextField(shownName, { if (it.length <= 90) shownName = it }, "Players see it as (optional)")
                MutedText("Shown in the turn order instead of the real name.")
            }
        }
        item {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppTextField(hp, { hp = it.filter(Char::isDigit).take(4) }, "HP", Modifier.weight(1f), keyboardType = KeyboardType.Number)
                    AppTextField(hpDice, { if (it.length <= 30) hpDice = it }, "HP dice (optional)", Modifier.weight(1.4f))
                }
                MutedText("For your reference, e.g. 6d8 + 18.")
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppTextField(ac, { ac = it.filter(Char::isDigit).take(2) }, "AC", Modifier.weight(1f), keyboardType = KeyboardType.Number)
                AppTextField(init, { v -> init = v.filter { it.isDigit() || it == '-' }.take(3) }, "Init +", Modifier.weight(1f), keyboardType = KeyboardType.Number)
                AppTextField(cr, { if (it.length <= 10) cr = it }, "CR", Modifier.weight(1f))
            }
        }
        item { SectionHeader("Attacks") }
        itemsIndexed(attacks) { i, a ->
            fun update(d: AttackDraft) { attacks = attacks.toMutableList().also { it[i] = d } }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppTextField(a.name, { if (it.length <= 90) update(a.copy(name = it)) }, "Attack ${i + 1} name", Modifier.weight(1f))
                    IconButton(onClick = { attacks = attacks.filterIndexed { j, _ -> j != i } }) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove attack ${i + 1}", tint = AppColors.Muted)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppTextField(a.toHit, { v -> update(a.copy(toHit = v.filter { it.isDigit() || it == '+' || it == '-' }.take(3))) }, "To hit", Modifier.weight(1f))
                    AppTextField(a.damage, { if (it.length <= 50) update(a.copy(damage = it)) }, "Damage (e.g. 1d8 + 2 slashing)", Modifier.weight(2f))
                }
            }
        }
        if (attacks.size < 12) item { TextButton(onClick = { attacks = attacks + AttackDraft() }) { Text("+ Add attack", color = AppColors.Gold) } }
        item { AppTextField(abilities, { abilities = it }, "Other abilities", singleLine = false) }
        if (!isNew) {
            item { MutedText(usedInEncounters(initial.usedIn)) }
            item { TextButton(onClick = { confirmDelete = true }) { Text("Delete monster", color = AppColors.DangerText) } }
        }
        error?.let { item { Text(it, color = AppColors.Error) } }
    }

    if (browsing) SrdMonsterBrowseSheet(all = srd, copied = copied, onPick = ::fillFrom, onDismiss = { browsing = false })

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${initial.name}?") },
            text = { Text(monsterDeleteWarning(initial.usedIn)) },
            confirmButton = {
                Button(onClick = {
                    confirmDelete = false
                    scope.launch {
                        val failed = http.deleteMonster(initial.id)
                        if (failed == null) { onChanged(); onDismiss() } else Toast.makeText(context, failed, Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep it") } },
        )
    }
}
