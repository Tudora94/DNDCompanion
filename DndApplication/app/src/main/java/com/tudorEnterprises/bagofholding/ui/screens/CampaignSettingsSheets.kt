package com.tudorEnterprises.bagofholding.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tudorEnterprises.bagofholding.dataStorage.tables.CampaignCharactersData
import com.tudorEnterprises.bagofholding.ui.components.AppTextField
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.Cinzel
import com.tudorEnterprises.bagofholding.ui.theme.LabelStyle

/** Where the campaign settings sheet is: the main list, a question before something drastic, or what happened. */
internal sealed interface SettingsStep {
    data object Main : SettingsStep
    data class Remove(val character: CampaignCharactersData) : SettingsStep
    data object Archive : SettingsStep
    data object Delete : SettingsStep
    data object Archived : SettingsStep
    data object Deleted : SettingsStep
}

/** "Wizard 7", or "" when the character has no sheet yet. */
internal fun CampaignCharactersData.classLine(): String =
    if (hasSheet) listOfNotNull(className?.takeIf { it.isNotBlank() }, level.takeIf { it > 0 }?.toString()).joinToString(" ") else ""

/**
 * The canvas's Campaign settings sheet: rename, the players (each with Remove), Archive (or Restore) and Delete. Each
 * drastic step asks first. [busy] is true while a call is out; [error] is the last call's message.
 */
@Composable
internal fun CampaignSettingsSheet(
    campaignName: String,
    archived: Boolean,
    characters: List<CampaignCharactersData>,
    step: SettingsStep,
    busy: Boolean,
    error: String?,
    onStep: (SettingsStep) -> Unit,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
    onRemove: (CampaignCharactersData) -> Unit,
    onArchive: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onBackToCampaigns: () -> Unit,
) {
    GmSheet("Campaign settings", onDismiss) {
        when (step) {
            SettingsStep.Main -> SettingsMain(campaignName, archived, characters, busy, error, onStep, onRename, onArchive)
            is SettingsStep.Remove -> {
                val name = step.character.characterName.orEmpty()
                Confirm(
                    "Remove $name?",
                    "They leave the campaign and the next live session. Their character stays theirs, and the items they hold go back to the campaign’s unassigned items.",
                    "Remove", danger = true, busy = busy, error = error,
                    onYes = { onRemove(step.character) }, onCancel = { onStep(SettingsStep.Main) },
                )
            }
            SettingsStep.Archive -> Confirm(
                "Archive this campaign?",
                "You can’t start new sessions. Everyone can still read the journal and recaps, and you can restore it from Your campaigns.",
                "Archive", danger = false, busy = busy, error = error,
                onYes = { onArchive(true) }, onCancel = { onStep(SettingsStep.Main) },
            )
            SettingsStep.Delete -> Confirm(
                "Delete this campaign?",
                "This permanently deletes its sessions, journal, items, prepared encounters and invite code. Players keep their characters. This can’t be undone.",
                "Yes, delete", danger = true, busy = busy, error = error,
                onYes = onDelete, onCancel = { onStep(SettingsStep.Main) },
            )
            SettingsStep.Archived -> Done("Archived. It’s under Archived in Your campaigns, where you can restore it.", onBackToCampaigns)
            SettingsStep.Deleted -> Done("The campaign has been deleted.", onBackToCampaigns)
        }
    }
}

@Composable
private fun ColumnScope.SettingsMain(
    campaignName: String,
    archived: Boolean,
    characters: List<CampaignCharactersData>,
    busy: Boolean,
    error: String?,
    onStep: (SettingsStep) -> Unit,
    onRename: (String) -> Unit,
    onArchive: (Boolean) -> Unit,
) {
    var draft by remember(campaignName) { mutableStateOf(campaignName) }
    val trimmed = draft.trim()
    val saved = trimmed == campaignName
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        AppTextField(draft, { draft = it.take(60) }, label = "Name", modifier = Modifier.weight(1f), labelAbove = true)
        OutlineAction(
            if (saved) "Saved" else "Save", { onRename(trimmed) },
            color = AppColors.GoldLight, border = AppColors.Gold, fontSize = 14,
            enabled = !saved && trimmed.isNotEmpty() && !busy,
            modifier = Modifier.padding(bottom = 6.dp),
        )
    }
    if (error != null) Text(error, fontSize = 14.sp, color = AppColors.Warning)

    Text("PLAYERS", style = LabelStyle)
    if (characters.isEmpty()) MutedLine("No one has joined yet.")
    characters.forEach { c ->
        val shape = RoundedCornerShape(12.dp)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(shape).background(AppColors.Background)
                .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(c.characterName.orEmpty(), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
                Text(c.classLine().ifEmpty { "No sheet yet" }, fontSize = 12.sp, color = AppColors.Muted)
            }
            OutlineAction("Remove", { onStep(SettingsStep.Remove(c)) }, color = AppColors.DangerText, enabled = !busy, modifier = Modifier.heightIn(max = 40.dp))
        }
    }

    Text("CAMPAIGN", style = LabelStyle, modifier = Modifier.padding(top = 6.dp))
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(shape).background(AppColors.Background).border(1.dp, AppColors.Border, shape)
            .clickable(role = Role.Button, enabled = !busy) { if (archived) onArchive(false) else onStep(SettingsStep.Archive) }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(if (archived) "Restore campaign" else "Archive campaign", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
        Text(
            if (archived) "Lets you start sessions and invite players again" else "Ends it but keeps the journal and recaps for everyone to read",
            fontSize = 12.sp, color = AppColors.Muted,
        )
    }
    OutlineAction(
        "Delete campaign", { onStep(SettingsStep.Delete) }, color = AppColors.DangerText, border = AppColors.DangerText,
        fontSize = 15, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    )
}

@Composable
private fun Confirm(
    title: String,
    body: String,
    yes: String,
    danger: Boolean,
    busy: Boolean,
    error: String?,
    onYes: () -> Unit,
    onCancel: () -> Unit,
) {
    Text(title, fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = AppColors.Text)
    Text(body, fontSize = 15.sp, lineHeight = 22.sp, color = AppColors.Muted)
    if (error != null) Text(error, fontSize = 14.sp, color = AppColors.Warning)
    if (danger) {
        OutlineAction(
            yes, onYes, color = AppColors.OnDanger, border = AppColors.DangerText, background = AppColors.Danger,
            fontSize = 16, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        )
    } else GoldAction(yes, onYes, enabled = !busy)
    CancelLink(onCancel)
}

@Composable
private fun Done(body: String, onBackToCampaigns: () -> Unit) {
    Text(body, fontSize = 15.sp, lineHeight = 22.sp, color = AppColors.Muted)
    GoldAction("Back to your campaigns", onBackToCampaigns)
}

@Composable
private fun CancelLink(onClick: () -> Unit) {
    Text(
        "Cancel", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Muted, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(role = Role.Button, onClick = onClick).padding(vertical = 12.dp),
    )
}

@Composable
private fun MutedLine(text: String) = Text(text, fontSize = 14.sp, color = AppColors.Muted)

/**
 * The canvas's Award a level sheet: tick the characters (everyone below level 20 starts ticked), then award. Their
 * players take the level on their own phones; until then the party shows "Levelling up".
 */
@Composable
internal fun AwardLevelSheet(
    characters: List<CampaignCharactersData>,
    done: Boolean,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onAward: (List<Int>) -> Unit,
) {
    val eligible = characters.filter { it.playerId != null && it.level < 20 && !it.levelUpPending }
    var chosen by remember(characters) { mutableStateOf(eligible.mapNotNull { it.playerId }.toSet()) }
    GmSheet(if (done) "Level awarded" else "Award a level", onDismiss) {
        if (done) {
            Text(
                "Their players see “Level up” on their character. Until they finish, the party list shows “Levelling up”.",
                fontSize = 15.sp, lineHeight = 22.sp, color = AppColors.Muted,
            )
            GoldAction("Done", onDismiss)
            return@GmSheet
        }
        Text(
            "Each character goes up one level. Their players choose hit points and ability scores on their own phone.",
            fontSize = 14.sp, lineHeight = 21.sp, color = AppColors.Muted,
        )
        if (characters.isEmpty()) MutedLine("No one has joined this campaign yet.")
        characters.forEach { c ->
            val id = c.playerId ?: return@forEach
            val can = c in eligible
            val on = can && id in chosen
            val shape = RoundedCornerShape(12.dp)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(shape)
                    .background(if (on) AppColors.CardSelected else AppColors.Background)
                    .border(1.dp, if (on) AppColors.Gold else AppColors.Border, shape)
                    .semantics { selected = on }
                    .clickable(role = Role.Checkbox, enabled = can) { chosen = if (on) chosen - id else chosen + id }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val box = RoundedCornerShape(6.dp)
                Box(
                    Modifier.size(22.dp).clip(box).background(if (on) AppColors.Gold else AppColors.Background)
                        .border(2.dp, if (on) AppColors.Gold else AppColors.Outline, box),
                    contentAlignment = Alignment.Center,
                ) { if (on) Text("✓", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = AppColors.OnGold) }
                Text(c.characterName.orEmpty(), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text, modifier = Modifier.weight(1f))
                val lv = c.level.coerceAtLeast(1)
                Text(
                    when {
                        c.levelUpPending -> "Levelling up"
                        lv >= 20 -> "Level 20"
                        on -> "Level $lv → ${lv + 1}"
                        else -> "Level $lv"
                    },
                    fontSize = 13.sp, color = if (on) AppColors.LiveBright else AppColors.Dim,
                )
            }
        }
        if (error != null) Text(error, fontSize = 14.sp, color = AppColors.Warning)
        val n = chosen.count { id -> eligible.any { it.playerId == id } }
        GoldAction(
            when (n) { 0 -> "Choose at least one character"; 1 -> "Level up 1 character"; else -> "Level up $n characters" },
            { onAward(chosen.toList()) },
            enabled = n > 0 && !busy,
        )
    }
}
