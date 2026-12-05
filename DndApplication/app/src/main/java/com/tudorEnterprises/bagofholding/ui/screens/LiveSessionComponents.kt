package com.tudorEnterprises.bagofholding.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tudorEnterprises.bagofholding.dataModels.Attendee
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic
import com.tudorEnterprises.bagofholding.ui.components.AppCard
import com.tudorEnterprises.bagofholding.ui.components.BodyText
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme

/** Green above half HP, orange above a quarter, red below. */
internal fun hpColor(current: Int, max: Int): Color = when (LiveSessionLogic.hpBand(current, max)) {
    LiveSessionLogic.HpBand.HEALTHY -> AppColors.Healthy
    LiveSessionLogic.HpBand.HURT -> AppColors.Hurt
    LiveSessionLogic.HpBand.CRITICAL -> AppColors.Error
}

@Composable
internal fun HpBar(current: Int, max: Int, modifier: Modifier = Modifier) {
    val colour = hpColor(current, max)
    Box(
        modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(AppColors.Border)
    ) {
        Box(Modifier.fillMaxWidth(LiveSessionLogic.hpFraction(current, max)).fillMaxHeight().background(colour))
    }
}

/** A round "−" or "+" button beside the HP. */
@Composable
internal fun HpStepButton(symbol: String, description: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = CircleShape,
        border = BorderStroke(1.dp, AppColors.Border),
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier.size(48.dp).semantics { contentDescription = description },
    ) {
        Text(symbol, color = AppColors.Text, fontSize = 22.sp)
    }
}

/** The red "LIVE" marker. */
@Composable
internal fun LivePill(modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.error, shape = RoundedCornerShape(50), modifier = modifier) {
        Text("LIVE", color = MaterialTheme.colorScheme.onError, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

/** Conditions in the warning colour, e.g. "Poisoned · Prone". Nothing when there are none. */
@Composable
internal fun ConditionsLine(conditions: List<String>?) {
    if (!conditions.isNullOrEmpty()) {
        Text(conditions.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = AppColors.Warning)
    }
}

/** A party member at the table: name, class and level, HP bar, HP and AC, conditions. */
@Composable
internal fun AttendeeCard(attendee: Attendee, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    AppCard(modifier = modifier.fillMaxWidth(), onClick = onClick, role = Role.Button) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(attendee.name, color = AppColors.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            MutedText(listOf("Lvl ${attendee.level}", attendee.className.orEmpty()).filter { it.isNotBlank() }.joinToString(" "))
        }
        if (!attendee.online) Text("Offline · catches up when back", color = AppColors.Dim, fontSize = 12.sp)
        HpBar(attendee.currentHp, attendee.maxHp, Modifier.padding(vertical = 4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BodyText(LiveSessionLogic.hpText(attendee.currentHp, attendee.maxHp, attendee.tempHp), Modifier.weight(1f))
            BodyText("AC ${attendee.armorClass}")
        }
        if (attendee.isDown) {
            Text(
                when (LiveSessionLogic.downState(attendee.deathSuccesses, attendee.deathFailures)) {
                    LiveSessionLogic.DownState.DEAD -> "Dead · three failed death saves"
                    LiveSessionLogic.DownState.STABLE -> "Down · stable"
                    LiveSessionLogic.DownState.DYING -> "Down · death saves ${attendee.deathSuccesses} of 3 · failures ${attendee.deathFailures} of 3"
                },
                style = MaterialTheme.typography.bodySmall, color = AppColors.Warning
            )
        }
        ConditionsLine(attendee.conditions)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Preview(showBackground = true, backgroundColor = 0xFF1E1220, name = "Party cards")
@Composable
internal fun AttendeeCardPreview() {
    DndApplicationTheme {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AttendeeCard(Attendee(1, 1, "Svalbard", "Bard", 3, 18, 20, 0, 14, emptyList()), onClick = {})
            AttendeeCard(Attendee(2, 2, "Mira", "Rogue", 3, 4, 21, 3, 15, listOf("Poisoned", "Prone")), onClick = {})
        }
    }
}
