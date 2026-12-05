package com.tudorEnterprises.bagofholding.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tudorEnterprises.bagofholding.dataModels.ChargeRecovery
import com.tudorEnterprises.bagofholding.dataModels.ItemDetails
import com.tudorEnterprises.bagofholding.dataModels.statLine
import com.tudorEnterprises.bagofholding.dataModels.summary
import com.tudorEnterprises.bagofholding.dataStorage.tables.CampaignCharactersData
import com.tudorEnterprises.bagofholding.ui.components.AppCard
import com.tudorEnterprises.bagofholding.ui.components.BodyText
import com.tudorEnterprises.bagofholding.ui.components.EmptyState
import com.tudorEnterprises.bagofholding.ui.components.LazyFormSheet
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.PrimaryButton
import com.tudorEnterprises.bagofholding.ui.components.SecondaryButton
import com.tudorEnterprises.bagofholding.ui.components.SectionHeader
import com.tudorEnterprises.bagofholding.ui.theme.AppColors

/** "3 of 7 charges" and when they come back, e.g. "Recharges at dawn". */
fun chargesText(details: ItemDetails): String = "${details.charges ?: 0} of ${details.maxCharges ?: 0} charges"

fun rechargeText(details: ItemDetails): String = when (val recovery = ChargeRecovery.fromValue(details.chargeRecovery)) {
    ChargeRecovery.Never -> "Doesn't recharge"
    else -> "Recharges " + recovery.label.replaceFirstChar { it.lowercase() }
}

/** The characters a player can hand an item to: everyone else in the campaign who has a character. */
fun giveAwayTargets(party: List<CampaignCharactersData>, myCharacterId: Int?): List<CampaignCharactersData> =
    party.filter { it.playerId != null && it.playerId != myCharacterId }.sortedBy { it.characterName?.lowercase() }

/** Category, rarity, attunement and the stat line. Shown only if the item has any of them. */
@Composable
internal fun ItemStatsCard(details: ItemDetails) {
    val summary = details.summary()
    val stats = details.statLine()
    if (summary.isEmpty() && stats.isEmpty()) return
    AppCard(Modifier.fillMaxWidth()) {
        if (summary.isNotEmpty()) Text(summary, color = AppColors.GoldLight, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        if (stats.isNotEmpty()) BodyText(stats)
    }
}

/**
 * GM only: what players call the item. While it's unidentified they see [ItemDetails.shownName];
 * [onReveal] shows them the real name (or hides it again).
 */
@Composable
internal fun NameRevealCard(realName: String, details: ItemDetails, onReveal: (Boolean) -> Unit) {
    if (details.shownName.isNullOrBlank()) return
    AppCard(Modifier.fillMaxWidth()) {
        SectionHeader("Name", if (details.nameRevealed) "Revealed" else "Unidentified", details.nameRevealed)
        if (details.nameRevealed) {
            BodyText("Players see \"$realName\".")
            SecondaryButton("Hide it again", onClick = { onReveal(false) }, modifier = Modifier.padding(top = 8.dp))
        } else {
            BodyText("Players see \"${details.shownName}\".")
            PrimaryButton("Reveal the real name", onClick = { onReveal(true) }, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

/** Charges left, with Use (for whoever holds it) and Refill (GM). Null actions aren't shown. */
@Composable
internal fun ChargesCard(details: ItemDetails, busy: Boolean, onUse: (() -> Unit)?, onRefill: (() -> Unit)?) {
    if (!details.hasCharges) return
    AppCard(Modifier.fillMaxWidth()) {
        SectionHeader("Charges")
        Text(chargesText(details), color = AppColors.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        MutedText(rechargeText(details))
        if (onUse != null || onRefill != null) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (onRefill != null) {
                    SecondaryButton("Refill", onClick = onRefill, enabled = !busy && (details.charges ?: 0) < (details.maxCharges ?: 0), modifier = Modifier.weight(1f))
                }
                if (onUse != null) {
                    PrimaryButton("Use a charge", onClick = onUse, enabled = !busy && (details.charges ?: 0) > 0, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/** A player picks who to hand the item to. */
@Composable
internal fun GiveAwaySheet(itemName: String, targets: List<CampaignCharactersData>, onDismiss: () -> Unit, onGive: (CampaignCharactersData) -> Unit) {
    LazyFormSheet(title = "Give $itemName to…", onDismiss = onDismiss, confirmText = null, onConfirm = {}) {
        if (targets.isEmpty()) {
            item { EmptyState("Nobody else in the campaign has a character yet.") }
        }
        items(targets, key = { it.id }) { character ->
            AppCard(Modifier.fillMaxWidth(), onClick = { onGive(character) }, role = androidx.compose.ui.semantics.Role.Button) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(character.characterName ?: "A character", color = AppColors.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Text("Give", color = AppColors.Gold, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
