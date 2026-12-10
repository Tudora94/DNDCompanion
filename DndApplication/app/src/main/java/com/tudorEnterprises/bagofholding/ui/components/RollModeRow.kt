package com.tudorEnterprises.bagofholding.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tudorEnterprises.bagofholding.objects.DiceLogic
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme

/**
 * Normal / Advantage / Disadvantage for a d20 roll (#243). The Dice tray, initiative, the GM's roll requests
 * and the sheet's attack rolls all use this one row, defaulting to Normal.
 */
@Composable
fun RollModeRow(
    mode: DiceLogic.Mode,
    onMode: (DiceLogic.Mode) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AppColors.Field).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        DiceLogic.Mode.entries.forEach { m ->
            val on = m == mode
            Box(
                Modifier.weight(1f).height(height).clip(RoundedCornerShape(9.dp))
                    .background(if (on) AppColors.CardSelected else Color.Transparent)
                    .semantics { selected = on }
                    .clickable(role = Role.Tab) { onMode(m) },
                contentAlignment = Alignment.Center,
            ) {
                Text(m.label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, color = if (on) AppColors.GoldLight else AppColors.Muted)
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF1E1220, widthDp = 360, name = "Roll mode")
@Composable
private fun RollModeRowPreview() {
    DndApplicationTheme { RollModeRow(DiceLogic.Mode.Advantage, {}) }
}
