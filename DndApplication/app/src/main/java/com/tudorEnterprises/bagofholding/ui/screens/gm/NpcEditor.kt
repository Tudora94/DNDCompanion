package com.tudorEnterprises.bagofholding.ui.screens.gm

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tudorEnterprises.bagofholding.dataModels.GmCampaign
import com.tudorEnterprises.bagofholding.dataModels.NOT_IN_A_CAMPAIGN
import com.tudorEnterprises.bagofholding.dataModels.Monster
import com.tudorEnterprises.bagofholding.dataModels.Npc
import com.tudorEnterprises.bagofholding.dataModels.NpcAttitude
import com.tudorEnterprises.bagofholding.dataModels.NpcSection
import com.tudorEnterprises.bagofholding.dataModels.NpcStatus
import com.tudorEnterprises.bagofholding.dataModels.partyText
import com.tudorEnterprises.bagofholding.dataModels.statLine
import com.tudorEnterprises.bagofholding.networking.GmHttp
import com.tudorEnterprises.bagofholding.ui.components.AppCard
import com.tudorEnterprises.bagofholding.ui.components.AppChip
import com.tudorEnterprises.bagofholding.ui.components.AppSwitch
import com.tudorEnterprises.bagofholding.ui.components.AppTextField
import com.tudorEnterprises.bagofholding.ui.components.BodyText
import com.tudorEnterprises.bagofholding.ui.components.LazyFormSheet
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.PrimaryButton
import com.tudorEnterprises.bagofholding.ui.components.SecondaryButton
import com.tudorEnterprises.bagofholding.ui.components.SectionHeader
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import kotlinx.coroutines.launch

/**
 * Creates or edits an NPC. For an existing NPC, the party actions (introduce, reveal the real name, reveal a secret,
 * heal, copy, move, delete) happen straight away; the form's fields are saved with Save. With [allowNoCampaign] (GM
 * tools) a new NPC can be kept out of every campaign until they're needed, then moved into one (#222).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NpcEditor(initial: Npc, campaigns: List<GmCampaign>, monsters: List<Monster>, onDismiss: () -> Unit, onChanged: () -> Unit, allowNoCampaign: Boolean = false) {
    val context = LocalContext.current
    val http = remember { GmHttp(context) }
    val scope = rememberCoroutineScope()
    val isNew = initial.id == 0
    var npc by remember { mutableStateOf(initial) }
    var sections by remember { mutableStateOf(initial.sections.orEmpty()) }
    var maxHp by remember { mutableStateOf(initial.maxHp.toString()) }
    var currentHp by remember { mutableStateOf(initial.currentHp.toString()) }
    var ac by remember { mutableStateOf(initial.armorClass.toString()) }
    var init by remember { mutableStateOf(initial.initiativeBonus.toString()) }
    var pickingStats by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    /** Runs a party action now; on success updates the editor with [after] and refreshes the list. */
    fun action(run: suspend () -> String?, after: (Npc) -> Npc, done: String) {
        if (busy) return
        busy = true
        scope.launch {
            val failed = run()
            busy = false
            if (failed == null) { npc = after(npc); toast(done); onChanged() } else toast(failed)
        }
    }

    LazyFormSheet(
        title = if (isNew) "New NPC" else npc.name.ifBlank { "NPC" },
        onDismiss = onDismiss,
        confirmText = if (busy) "Saving…" else "Save",
        confirmEnabled = !busy && npc.name.isNotBlank(),
        onConfirm = {
            val max = maxHp.toIntOrNull(); val cur = currentHp.toIntOrNull(); val armour = ac.toIntOrNull(); val bonus = init.removePrefix("+").toIntOrNull()
            error = when {
                max == null || max !in 1..9999 -> "HP must be between 1 and 9999"
                !isNew && (cur == null || cur !in 0..max) -> "Current HP must be between 0 and $max"
                armour == null || armour !in 0..50 -> "AC must be between 0 and 50"
                bonus == null || bonus !in -10..20 -> "Initiative bonus must be between -10 and +20"
                sections.any { it.title.isBlank() } -> "Give each secret section a title"
                else -> null
            }
            if (error == null) {
                busy = true
                scope.launch {
                    val (_, failed) = http.saveNpc(npc.copy(maxHp = max!!, armorClass = armour!!, initiativeBonus = bonus!!), sections, if (isNew) null else cur)
                    busy = false
                    if (failed == null) { onChanged(); onDismiss() } else error = failed
                }
            }
        },
    ) {
        if (isNew && (campaigns.size > 1 || allowNoCampaign)) {
            item {
                Column {
                    SectionHeader("Campaign")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (allowNoCampaign) AppChip(NOT_IN_A_CAMPAIGN, selected = npc.campaignId == null, onClick = { npc = npc.copy(campaignId = null) })
                        campaigns.forEach { c -> AppChip(c.name, selected = npc.campaignId == c.id, onClick = { npc = npc.copy(campaignId = c.id) }) }
                    }
                    if (npc.campaignId == null) MutedText("Kept in GM tools. Move them into a campaign when you need them.")
                }
            }
        } else if (!isNew) {
            item { MutedText(if (npc.campaignId == null) "$NOT_IN_A_CAMPAIGN: kept in GM tools" else npc.campaignName.orEmpty()) }
        }
        item { AppTextField(npc.name, { if (it.length <= 90) npc = npc.copy(name = it) }, "Name") }
        item {
            Column {
                AppTextField(npc.shownName.orEmpty(), { if (it.length <= 90) npc = npc.copy(shownName = it) }, "Players know them as (optional)")
                MutedText("If the party doesn't know who they really are. You reveal the real name later.")
            }
        }
        item { AppTextField(npc.role.orEmpty(), { if (it.length <= 100) npc = npc.copy(role = it) }, "Role (e.g. Innkeeper)") }
        item { AppTextField(npc.location.orEmpty(), { if (it.length <= 100) npc = npc.copy(location = it) }, "Location") }
        item { AppTextField(npc.faction.orEmpty(), { if (it.length <= 100) npc = npc.copy(faction = it) }, "Faction") }
        item {
            Column {
                SectionHeader("Status")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NpcStatus.entries.forEach { s -> AppChip(s.label, selected = npc.status == s.value, onClick = { npc = npc.copy(status = s.value) }) }
                }
            }
        }
        item {
            Column {
                SectionHeader("Attitude to the party")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NpcAttitude.entries.forEach { a ->
                        AppChip(a.label, selected = npc.attitude == a.value, onClick = { npc = npc.copy(attitude = if (npc.attitude == a.value) 0 else a.value) })
                    }
                }
                MutedText("Only you see their attitude.")
            }
        }

        // Stat block: custom numbers, or copied from one of your monsters.
        item {
            Column {
                SectionHeader("Stat block")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(npc.statMonsterName?.let { "$it stats" } ?: "Custom stats", color = AppColors.Text, fontWeight = FontWeight.SemiBold)
                        MutedText("AC ${ac.ifBlank { "–" }} · HP ${maxHp.ifBlank { "–" }} · Init ${init.ifBlank { "0" }}")
                    }
                    TextButton(onClick = { pickingStats = !pickingStats }) { Text(if (pickingStats) "Done" else "Change", color = AppColors.Gold) }
                }
                if (pickingStats) {
                    if (monsters.isEmpty()) MutedText("Your monster library is empty. Type their stats below.")
                    monsters.forEach { m ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f)) {
                                BodyText(m.name)
                                MutedText(m.statLine())
                            }
                            TextButton(onClick = {
                                npc = npc.copy(statMonsterId = m.id, statMonsterName = m.name)
                                maxHp = m.hp.toString(); ac = m.armorClass.toString(); init = m.initiativeBonus.toString()
                                if (isNew) currentHp = m.hp.toString()
                                pickingStats = false
                            }) { Text("Use", color = AppColors.Gold) }
                        }
                    }
                    TextButton(onClick = { npc = npc.copy(statMonsterId = null, statMonsterName = null); pickingStats = false }) { Text("Custom stats", color = AppColors.Gold) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppTextField(maxHp, { maxHp = it.filter(Char::isDigit).take(4) }, "Max HP", Modifier.weight(1f), keyboardType = KeyboardType.Number)
                    AppTextField(ac, { ac = it.filter(Char::isDigit).take(2) }, "AC", Modifier.weight(1f), keyboardType = KeyboardType.Number)
                    AppTextField(init, { v -> init = v.filter { it.isDigit() || it == '-' }.take(3) }, "Init +", Modifier.weight(1f), keyboardType = KeyboardType.Number)
                }
            }
        }
        if (!isNew) {
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    SectionHeader("Current HP")
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AppTextField(currentHp, { currentHp = it.filter(Char::isDigit).take(4) }, "HP now", Modifier.weight(1f), keyboardType = KeyboardType.Number)
                        Text("of ${npc.maxHp}", color = AppColors.Muted)
                    }
                    MutedText("Carries over from one fight to the next.")
                    if (npc.currentHp < npc.maxHp && npc.status != NpcStatus.Dead.value) {
                        SecondaryButton("Heal to full", onClick = {
                            action({ http.healToFull(npc.id) }, { it.copy(currentHp = it.maxHp) }, "Healed to full")
                            currentHp = npc.maxHp.toString()
                        }, enabled = !busy, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
        item {
            Column {
                AppTextField(npc.description.orEmpty(), { npc = npc.copy(description = it) }, "Description", singleLine = false)
                MutedText("Players see this once you introduce them.")
            }
        }
        item {
            Column {
                AppTextField(npc.notes.orEmpty(), { npc = npc.copy(notes = it) }, "GM notes", singleLine = false)
                MutedText("Never shown to players. Voice, mannerisms, what they want.")
            }
        }
        item { SectionHeader("Secret sections · revealed one at a time") }
        itemsIndexed(sections) { i, section ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppTextField(section.title, { v -> if (v.length <= 255) sections = sections.toMutableList().also { it[i] = section.copy(title = v) } }, "Title (e.g. Her brother)", Modifier.weight(1f))
                    IconButton(onClick = { sections = sections.filterIndexed { j, _ -> j != i } }) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove section", tint = AppColors.Muted)
                    }
                }
                AppTextField(section.body, { v -> sections = sections.toMutableList().also { it[i] = section.copy(body = v) } }, "What it reveals", singleLine = false)
                if (section.id != 0) {
                    // Saved sections are revealed straight away; new ones can be revealed once saved.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (section.isRevealed) "Revealed to the party" else "Hidden", color = if (section.isRevealed) AppColors.Gold else AppColors.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        AppSwitch(section.isRevealed, { on ->
                            action({ http.setSectionRevealed(section.id, on) }, { it }, if (on) "Revealed" else "Hidden again")
                            sections = sections.toMutableList().also { it[i] = section.copy(isRevealed = on) }
                        })
                    }
                } else {
                    MutedText("Hidden. Save to be able to reveal it.")
                }
            }
        }
        item { TextButton(onClick = { sections = sections + NpcSection() }) { Text("+ Add secret section", color = AppColors.Gold) } }

        if (!isNew && npc.campaignId == null) {
            item {
                Column {
                    SectionHeader("Move into a campaign")
                    MutedText("They leave GM tools and join that campaign as they are: HP, secrets and all.")
                    if (campaigns.isEmpty()) MutedText("You don't have any campaigns yet.")
                    campaigns.forEach { c ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text(c.name, color = AppColors.Text, modifier = Modifier.weight(1f))
                            TextButton(onClick = { action({ http.moveToCampaign(npc.id, c.id) }, { it.copy(campaignId = c.id, campaignName = c.name) }, "Moved to ${c.name}") }, enabled = !busy) {
                                Text("Move", color = AppColors.Gold)
                            }
                        }
                    }
                }
            }
            item { TextButton(onClick = { confirmDelete = true }) { Text("Delete NPC", color = AppColors.DangerText) } }
        }
        if (!isNew && npc.campaignId != null) {
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    SectionHeader("With the party")
                    BodyText(npc.partyText())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        if (!npc.introduced) {
                            PrimaryButton("Introduce to the party", onClick = { action({ http.introduce(npc.id) }, { it.copy(introduced = true) }, "The party has met them") }, enabled = !busy)
                        }
                        if (npc.nameHidden) {
                            SecondaryButton("Reveal their real name", onClick = { action({ http.revealName(npc.id) }, { it.copy(nameRevealed = true) }, "Real name revealed") }, enabled = !busy)
                        }
                    }
                }
            }
            val others = campaigns.filter { it.id != npc.campaignId }
            if (others.isNotEmpty()) {
                item {
                    Column {
                        SectionHeader("Use them in another campaign")
                        MutedText("The copy is someone that party hasn't met: full HP, secrets hidden.")
                        others.forEach { c ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Text(c.name, color = AppColors.Text, modifier = Modifier.weight(1f))
                                TextButton(onClick = { action({ http.copyNpc(npc.id, c.id) }, { it }, "Copied to ${c.name}") }, enabled = !busy) { Text("Copy", color = AppColors.Gold) }
                            }
                        }
                    }
                }
            }
            item { TextButton(onClick = { confirmDelete = true }) { Text("Delete NPC", color = AppColors.DangerText) } }
        }
        error?.let { item { Text(it, color = AppColors.Error) } }
    }

    if (confirmDelete) {
        val usedIn = npc.usedIn.orEmpty()
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${npc.name}?") },
            text = {
                Text(
                    (if (usedIn.isEmpty()) "" else "They're in ${usedIn.joinToString(", ")}; deleting them takes them out. ") +
                        (if (npc.introduced) "The party's journal loses them too. " else "") + "This can't be undone."
                )
            },
            confirmButton = {
                Button(onClick = {
                    confirmDelete = false
                    scope.launch {
                        val failed = http.deleteNpc(npc.id)
                        if (failed == null) { onChanged(); onDismiss() } else toast(failed)
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep them") } },
        )
    }
}
