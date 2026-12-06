package com.tudorEnterprises.bagofholding.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tudorEnterprises.bagofholding.dataStorage.tables.CharacterNameData
import com.tudorEnterprises.bagofholding.ui.components.CanvasIcons
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.Cinzel
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme

/**
 * A character on the Characters list, as the design canvas draws it: initial tile, name, "Lvl 7 · Half-Elf Wizard"
 * (when the sheet has them), the campaign in blue or "No campaign yet", and a chevron. Tapping opens the sheet.
 */
@Composable
fun GetCharacterButtons(
    characterName: CharacterNameData,
    onOpen: () -> Unit,
    level: Int? = null,
    species: String? = null,
    className: String? = null,
) {
    val card = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().clip(card).background(AppColors.Card).border(1.dp, AppColors.Border, card)
            .clickable(role = Role.Button, onClick = onOpen).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val tile = RoundedCornerShape(14.dp)
        Box(
            Modifier.size(60.dp).clip(tile).background(AppColors.CardRaised).border(1.dp, AppColors.Outline, tile),
            contentAlignment = Alignment.Center,
        ) {
            Text(characterName.characterName.trim().firstOrNull()?.uppercase() ?: "?", fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = AppColors.GoldLight)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                characterName.characterName,
                fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = AppColors.Text,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val build = listOf(species, className).mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }.joinToString(" ")
            val summary = listOfNotNull(level?.takeIf { it > 0 }?.let { "Lvl $it" }, build.takeIf { it.isNotEmpty() }).joinToString(" · ")
            if (summary.isNotBlank()) Text(summary, fontSize = 13.sp, color = AppColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val campaign = characterName.campaignName?.takeIf { it.isNotBlank() }
            Text(
                campaign ?: "No campaign yet",
                color = if (campaign != null) AppColors.InfoText else AppColors.Dim,
                fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(CanvasIcons.Chevron, contentDescription = null, tint = AppColors.Dim, modifier = Modifier.size(18.dp))
    }
}

@Preview
@Composable
private fun GetCharacterButtonsPreview() {
    DndApplicationTheme {
        GetCharacterButtons(CharacterNameData("Mira Ashgrove", 1, campaignName = "The Sunken Crown"), {}, 3, "Half-Elf", "Bard")
    }
}
