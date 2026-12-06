package com.tudorEnterprises.bagofholding.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tudorEnterprises.bagofholding.dataStorage.tables.CharacterNameData
import com.tudorEnterprises.bagofholding.ui.components.AppTextField
import com.tudorEnterprises.bagofholding.ui.components.CanvasIcons
import com.tudorEnterprises.bagofholding.ui.screens.GmSheet
import com.tudorEnterprises.bagofholding.ui.screens.GoldAction
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.Cinzel
import com.tudorEnterprises.bagofholding.ui.theme.LabelStyle

/** Where joining has got to: typing the code, waiting for the server, or done. */
sealed interface JoinState {
    data object Form : JoinState
    data object Joining : JoinState
    data class Failed(val message: String) : JoinState
    data class Joined(val characterName: String, val campaignName: String?) : JoinState
}

/**
 * Join a campaign from the Characters list, as the design canvas has it: the code from the GM, which character to
 * bring, then "<name> is now at the table". [state] comes from the screen, which does the joining in [onJoin].
 */
@Composable
fun JoinCampaignWithCharacterSheet(
    characters: List<CharacterNameData>,
    state: JoinState,
    meta: (CharacterNameData) -> String = { "" },
    onDismiss: () -> Unit,
    onJoin: (roomCode: String, character: CharacterNameData) -> Unit,
) {
    var code by remember { mutableStateOf("") }
    var chosenId by remember { mutableStateOf(characters.singleOrNull()?.syncCharacterId) }
    val chosen = characters.firstOrNull { it.syncCharacterId == chosenId }

    GmSheet("Join a campaign", onDismiss) {
        if (state is JoinState.Joined) {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.size(56.dp).clip(CircleShape).background(AppColors.Info), contentAlignment = Alignment.Center) {
                    Icon(CanvasIcons.Check, contentDescription = null, tint = AppColors.InfoText, modifier = Modifier.size(26.dp))
                }
                Text(
                    state.campaignName?.takeIf { it.isNotBlank() }?.let { "You’re in: $it" } ?: "You’re in",
                    fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = AppColors.Text, textAlign = TextAlign.Center,
                )
                Text(
                    "${state.characterName} is now at the table. Your GM can see your sheet during sessions.",
                    fontSize = 14.sp, lineHeight = 21.sp, color = AppColors.Muted, textAlign = TextAlign.Center,
                )
            }
            GoldAction("Done", onDismiss)
            return@GmSheet
        }
        AppTextField(value = code, onValueChange = { code = it.uppercase().take(20) }, label = "Campaign code", labelAbove = true)
        Text("BRING WHICH CHARACTER?", style = LabelStyle)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            characters.forEach { c ->
                val on = c.syncCharacterId == chosenId
                val shape = RoundedCornerShape(12.dp)
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(shape)
                        .background(if (on) AppColors.CardSelected else AppColors.Background)
                        .border(1.dp, if (on) AppColors.Gold else AppColors.Border, shape)
                        .semantics { selected = on }
                        .clickable(role = Role.RadioButton) { chosenId = c.syncCharacterId }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(AppColors.CardRaised), contentAlignment = Alignment.Center) {
                        Text(c.characterName.trim().firstOrNull()?.uppercase() ?: "?", fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = AppColors.GoldLight)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(c.characterName, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        meta(c).takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 12.sp, color = AppColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
        }
        if (state is JoinState.Failed) Text(state.message, fontSize = 14.sp, color = AppColors.Warning)
        GoldAction(
            if (state is JoinState.Joining) "Joining…" else "Join campaign",
            { chosen?.let { onJoin(code.trim(), it) } },
            enabled = code.isNotBlank() && chosen != null && state !is JoinState.Joining,
        )
    }
}
