package com.tudorEnterprises.dndapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.tudorEnterprises.dndapp.dataModels.Attendee
import com.tudorEnterprises.dndapp.objects.LiveSessionLogic
import com.tudorEnterprises.dndapp.ui.theme.DndApplicationTheme

private val Healthy = Color(0xFF1F8A4C)
private val Hurt = Color(0xFFC96A12)

@Composable
internal fun HpBar(current: Int, max: Int, modifier: Modifier = Modifier) {
    val colour = when (LiveSessionLogic.hpBand(current, max)) {
        LiveSessionLogic.HpBand.HEALTHY -> Healthy
        LiveSessionLogic.HpBand.HURT -> Hurt
        LiveSessionLogic.HpBand.CRITICAL -> MaterialTheme.colorScheme.error
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Box(Modifier.fillMaxWidth(LiveSessionLogic.hpFraction(current, max)).fillMaxHeight().background(colour))
    }
}

/** The red "LIVE" marker. */
@Composable
internal fun LivePill(modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.error, shape = RoundedCornerShape(50), modifier = modifier) {
        Text("LIVE", color = MaterialTheme.colorScheme.onError, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

/** Conditions in the error colour, e.g. "Poisoned · Prone". Nothing when there are none. */
@Composable
internal fun ConditionsLine(conditions: List<String>?) {
    if (!conditions.isNullOrEmpty()) {
        Text(conditions.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}

/** A party member at the table: name, class and level, HP bar, HP and AC, conditions. */
@Composable
internal fun AttendeeCard(attendee: Attendee, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val content: @Composable () -> Unit = {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(attendee.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                listOf("Lvl ${attendee.level}", attendee.className.orEmpty()).filter { it.isNotBlank() }.joinToString(" "),
                style = MaterialTheme.typography.bodySmall
            )
            HpBar(attendee.currentHp, attendee.maxHp, Modifier.padding(vertical = 4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(LiveSessionLogic.hpText(attendee.currentHp, attendee.maxHp, attendee.tempHp), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text("AC ${attendee.armorClass}", style = MaterialTheme.typography.bodyMedium)
            }
            ConditionsLine(attendee.conditions)
        }
    }
    if (onClick != null) Card(onClick = onClick, modifier = modifier.fillMaxWidth()) { content() }
    else Card(modifier = modifier.fillMaxWidth()) { content() }
}

@OptIn(ExperimentalLayoutApi::class)
@Preview(showBackground = true, name = "Party cards")
@Composable
internal fun AttendeeCardPreview() {
    DndApplicationTheme {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AttendeeCard(Attendee(1, 1, "Svalbard", "Bard", 3, 18, 20, 0, 14, emptyList()), onClick = {})
            AttendeeCard(Attendee(2, 2, "Mira", "Rogue", 3, 4, 21, 3, 15, listOf("Poisoned", "Prone")), onClick = {})
        }
    }
}
